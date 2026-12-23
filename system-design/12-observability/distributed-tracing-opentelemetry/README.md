# Distributed Tracing with OpenTelemetry

> Status: DONE. Notes only, no runnable code.

## 1. Concept

| Term | Meaning |
|---|---|
| **Trace** | The path of one request through all services |
| **Span** | One step with start, duration, status and attributes |
| **Parent span** | The step that started this one |
| **Context propagation** | Passing the trace ID to the next service or thread |
| **Baggage** | Additional values that travel along |
| **Sampling** | Choosing which traces are stored |

```mermaid
gantt
    title One checkout, 900 ms
    dateFormat x
    axisFormat %L ms
    section Gateway
    POST /checkout           :0, 900ms
    section Orders
    checkout                 :20, 860ms
    SELECT cart              :30, 30ms
    section Pricing
    price                    :70, 100ms
    section Payments
    charge                   :180, 670ms
    card provider            :200, 640ms
```

One look shows it: the card provider takes 640 of 900 ms. Optimising the SQL query would achieve nothing.

**OpenTelemetry (OTel)** is the open standard for producing and transporting such data: APIs, SDKs, the **OTLP** protocol, naming conventions and the **Collector**. It does not store or display anything. Tempo, Jaeger and commercial products do that.

## 2. Why It Matters for an Architect

- **In a distributed system, nobody sees the whole path.** Each team's dashboard is green, and the customer waits.
- **Traces show the real architecture**, including calls that are missing from the diagram.
- **Propagation works only if everyone takes part.** One service that does not forward the header splits the trace.
- **OTel avoids vendor lock-in** in code. Changing the provider becomes configuration in the Collector.

## 3. How the Context Travels

The W3C header `traceparent` carries the context. From a test:

```
traceparent: 00-73f9f63d8a2c99283ecf0b1bacdc1ec4-d70b67b461d263ff-03
             │  └─ trace ID: the same everywhere  └─ parent span   └─ flags: lowest bit = sampled
             version
```

```mermaid
sequenceDiagram
    participant G as Gateway
    participant O as Orders
    participant K as Kafka
    participant S as Shipping
    G->>O: HTTP header traceparent
    O->>K: message header traceparent
    K->>S: message header traceparent
    Note over G,S: one trace ID, although Shipping<br/>works seconds later
```

HTTP, gRPC and message brokers all have headers. A database table does not: with an [outbox](../../06-messaging-and-streaming/transactional-outbox), store `traceparent` in a column and restore it when sending.

## 4. Scenario: The Broken Trace

A trace ends in the Orders service, although Orders calls Pricing. Two ways of creating a client were compared in a test:

| Client | Header sent | Result |
|---|---|---|
| Injected `RestClient.Builder` | `traceparent: 00-73f9f6...` | Pricing continues the trace |
| `RestClient.create(url)` | **none** | Pricing starts a **new, unrelated trace** |

```java
@Component
class PricingClient {
    private final RestClient http;

    PricingClient(RestClient.Builder builder) {          // configured by Boot: observed and propagating
        this.http = builder.baseUrl("http://pricing").build();
    }
}
```

| Cause of a broken trace | Fix |
|---|---|
| Client created with `new` or `create()` | Use Boot's injected builder |
| `@Async` or own executor | `ContextPropagatingTaskDecorator`; confirmed in [Structured Logging](../structured-logging#4-scenario-following-one-request) |
| Kafka without observation | `spring.kafka.template.observation-enabled` and `spring.kafka.listener.observation-enabled` |
| Proxy or gateway removes headers | Allow `traceparent` and `tracestate` |
| Old services use B3 headers | `management.tracing.propagation.produce: W3C, B3` during the migration |
| WebFlux loses the ID in logs | `spring.reactor.context-propagation: auto` |

There is no error message for any of these. A good test is a request through the entire system that expects **one** trace ID at the end.

At the edge, decide whether to accept a `traceparent` from outside. Strangers could otherwise force sampling or mix their IDs into yours. Usually the gateway starts a new trace.

## 5. Scenario: Reading a Trace

| Pattern in the trace | Probable cause | Fix |
|---|---|---|
| 50 equal short SQL spans in a row | N+1 query | Fetch join; see [JPA Performance](../../05-databases/jpa-hibernate-performance) |
| Independent calls one after another | Sequential code | Run them in parallel |
| Gap without spans | Waiting for a pool, GC, or missing instrumentation | Check pool metrics, add a span |
| Client span much longer than server span | Network or queue in front of the server | Connection pool, overload |
| Same call three times | Retries | Find out why the first ones fail |
| Large distance between sending and receiving | Consumer lag | [Kafka](../../06-messaging-and-streaming/kafka) consumers |

> **Code:** [`FanOutClient`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/fanout/FanOutClient.java) turns the second pattern into parallel calls.

## 6. Scenario: What to Keep

```
2,000 requests/s × 20 spans × 500 bytes = 20 MB/s = 1.7 TB per day
```

Nearly all of these show normal requests that nobody will open.

```mermaid
flowchart TB
    subgraph Head["Head sampling: decide at the start"]
        H1["First service<br/>rolls the dice: 10 %"] --> H2["All others follow<br/>the flag"]
    end
    subgraph Tail["Tail sampling: decide at the end"]
        T1["Everything goes to<br/>the Collector"] --> T2{"Error or slow?"}
        T2 -->|yes| T3["Keep all"]
        T2 -->|no| T4["Keep 1 %"]
    end
```

| | Head | Tail |
|---|---|---|
| Decides knowing the result | No, errors are lost as well | Yes |
| Cost in services and network | Low | Full volume to the Collector |
| Operation | Trivial | Collectors need memory, and all spans of a trace must reach the same one |

**Boot samples 10 % by default** (`management.tracing.sampling.probability: 0.1`). A frequent question is therefore "where is my trace?". Set `1.0` for development, and decide deliberately for production. Trace IDs appear in logs even for requests that were not sampled.

Do not calculate request counts or error rates from sampled traces. That is what metrics are for.

## 7. Instrument Once: the Observation API

In Spring, one **observation** produces a metric and a span together:

```java
String result = Observation.createNotStarted("fraud.check", observationRegistry)
        .lowCardinalityKeyValue("provider", "acme")        // metric label AND span attribute
        .highCardinalityKeyValue("order.id", orderId)      // span attribute only
        .observe(() -> fraudClient.check(orderId));
```

A test confirmed the separation: the metric was `fraud_check_seconds_count{error="none",provider="acme"}`, without the order ID.

Or use an annotation:

```java
@Observed(name = "pricing.calculate", contextualName = "calculate-price")
public int price() { ... }
```

This needs `management.observations.annotations.enabled: true` and `spring-boot-starter-aspectj`. Like `@Transactional`, it works through a proxy, so self-invocation is not observed.

**Do not wrap every method.** Good candidates are remote calls that are not instrumented automatically, and important business steps. For methods, use a [profiler](../../10-java-platform-at-scale/performance-tuning-and-profiling).

## 8. Library or Agent?

| | Spring Boot starter | OpenTelemetry Java agent |
|---|---|---|
| Setup | Dependency and configuration | `-javaagent:opentelemetry-javaagent.jar`, no code change |
| Coverage | What Spring and libraries observe | Very many libraries, including old ones |
| Fits | Spring services you maintain | Legacy systems, mixed frameworks |
| Cost | Small | Slower start, more memory |
| Risk | Gaps outside Spring | Changes bytecode; test it with each update |

Choose **one** per service. Both together create duplicate spans.

## 9. The Collector

```mermaid
flowchart LR
    A["Services"] -->|OTLP| R["Receivers"]
    subgraph Collector
        R --> P["Processors<br/>memory limit, mask,<br/>sample, batch"] --> E["Exporters"]
    end
    E --> T[("Traces")]
    E --> M[("Metrics")]
    E --> L[("Logs")]
```

```yaml
receivers:
  otlp:
    protocols:
      http: { endpoint: 0.0.0.0:4318 }
processors:
  memory_limiter: { check_interval: 1s, limit_mib: 1024 }
  attributes/mask:
    actions:
      - { key: http.request.header.authorization, action: delete }
  tail_sampling:
    decision_wait: 10s
    policies:
      - { name: errors, type: status_code, status_code: { status_codes: [ERROR] } }
      - { name: slow, type: latency, latency: { threshold_ms: 1000 } }
      - { name: rest, type: probabilistic, probabilistic: { sampling_percentage: 1 } }
  batch: {}
exporters:
  otlphttp: { endpoint: http://tempo:4318 }
service:
  pipelines:
    traces:
      receivers: [otlp]
      processors: [memory_limiter, attributes/mask, tail_sampling, batch]
      exporters: [otlphttp]
```

`tail_sampling` is part of the *contrib* distribution. With several Collectors, a first layer must distribute by trace ID.

If the Collector fails, services must continue: spans are sent asynchronously and dropped when the queue is full. **Losing telemetry is acceptable, losing requests is not.**

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Head vs tail sampling | Cheap; misses rare errors | Keeps the interesting ones; more infrastructure |
| Starter vs agent | Explicit, light | No code change; more overhead |
| Direct export vs Collector | One component less | Masking, routing, change of vendor |
| Many vs few attributes | Better questions; volume, privacy | Cheap; less insight |
| One trace vs linked traces for messages | Everything in one picture; can last hours | Clear parts; must follow the link |

## 11. Anti-patterns

- **Tracing only some services.** The value is in the connection.
- **A span for every method.**
- **IDs in span names:** `GET /orders/42`. Use the template, and put the ID into an attribute.
- **Personal data in attributes or baggage.** Baggage is sent as a header to *every* called service, including external ones.
- **100 % sampling in production without knowing the volume.**
- **Your own correlation header** beside `traceparent`.
- **Marking expected results as errors**, such as a 404.

## 12. Java / Spring Toolkit

```yaml
management:
  tracing:
    sampling.probability: 0.1
  opentelemetry:
    tracing.export.otlp.endpoint: http://collector:4318/v1/traces
  observations.annotations.enabled: true
```

The starter is `spring-boot-starter-opentelemetry`. **Names have moved:** in Boot 4.2, `management.otlp.tracing.endpoint` is deprecated in favour of `management.opentelemetry.tracing.export.otlp.endpoint`, and many guides still show the old one.

The starter also exports metrics through OTLP. If Prometheus scrapes them already, switch that off with `management.otlp.metrics.export.enabled: false`.

## 13. Design Checklist

- [ ] All services use W3C Trace Context, gateways and brokers included
- [ ] HTTP clients come from Boot's injected builders
- [ ] Context survives thread changes and messages
- [ ] An end-to-end test expects a single trace ID
- [ ] `service.name` is set and unique
- [ ] The sampling rate is a decision, with the volume calculated
- [ ] Errors and slow requests are kept
- [ ] Span names have few variants; IDs are attributes
- [ ] No personal data in attributes or baggage
- [ ] A failure of the Collector does not affect requests
- [ ] Logs contain the trace ID, and tools link both

---

## 14. Interview Questions

1. **What is the difference between a trace and a span?**
   A span is one step. A trace is the tree of all spans with the same trace ID.

2. **How does the context get from one service to the next?**
   In the `traceparent` header, for HTTP as well as messages. It contains trace ID, parent span and sampling flag.

3. **Traces break at one service. What do you check?**
   Whether the client was created by the framework, thread changes, message headers, and proxies that remove headers.

4. **Head or tail sampling?**
   Head is cheap but decides blindly. Tail keeps errors and slow requests, and needs Collectors that see complete traces.

5. **Why use a Collector?**
   It separates services from the backend and offers masking, sampling and routing in one place.

6. **How do traces and metrics complement each other?**
   Metrics cover all requests and show that something is wrong. Traces explain individual requests. Exemplars link the two.

7. **How do you trace asynchronous processing?**
   Pass the context in message headers. For long delays or batches, use span links instead of a parent-child relation.

8. **How would you introduce tracing in 60 services?**
   Standardise headers first, deploy a Collector, use a shared starter or the agent, and begin with the most important user journey.

---

## 15. References

- OpenTelemetry documentation: *Concepts*, *Sampling*, *Collector*, *Semantic Conventions* (opentelemetry.io)
- W3C Recommendation, *Trace Context*
- Micrometer documentation, *Observation* and *Tracing* (docs.micrometer.io)
- Spring Boot reference, *Tracing* and *OpenTelemetry* (docs.spring.io)
- Benjamin Sigelman et al., *Dapper, a Large-Scale Distributed Systems Tracing Infrastructure* (Google, 2010)
- Austin Parker et al., *Learning OpenTelemetry* (2024)
