# Distributed Tracing

## 1. What is the concept?

Following one request across processes as a tree of timed **spans** that share a trace ID.

## 2. Why is it required?

When checkout takes 3 s across six services, each service's own metrics can look normal. Only a trace shows where the time went and what ran sequentially.

## 3. Business problem it solves

It shortens diagnosis and ends the argument between teams about whose service is slow.

## 4. Architecture and design

| Element | Role |
|---|---|
| Instrumentation | Creates spans (Micrometer Observation or the OpenTelemetry agent) |
| Propagation | W3C `traceparent` header |
| Collector | Batches, samples, redacts, routes |
| Backend | Stores and displays (Jaeger) |

**Correlation ID** and **trace ID** are different. The first is a business-facing reference that may span several requests; the second identifies one trace. Record the correlation ID as a span attribute.

## 5. How it works internally

`traceparent: 00-<32 hex trace id>-<16 hex parent span id>-01`. The gateway continues a valid incoming context or starts a new one, creates a server span, then a client span per upstream call, and injects the header.

Spring Boot 4 offers `spring-boot-starter-opentelemetry`, which exports over OTLP. It samples **10%** by default, so set `management.tracing.sampling.probability=1.0` in labs.

| Sampling | Decision | Trade-off |
|---|---|---|
| Head | At the start | Cheap, misses rare errors |
| Tail | After completion, in the collector | Keeps errors and slow traces, needs memory |

## 6. Real-world enterprise example

A trace of a slow checkout showed four pricing calls in sequence, 300 ms each. Running them in parallel saved 900 ms. No single service had looked slow.

## 7. Architecture diagram

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant O as Order service
  participant P as Payment service
  participant T as Collector / Jaeger
  C->>G: POST /orders
  Note over G: trace abc, span 1
  G->>O: traceparent abc, parent 1
  Note over O: span 2
  O->>P: traceparent abc, parent 2
  Note over P: span 3
  G--)T: export asynchronously
  O--)T: export asynchronously
  P--)T: export asynchronously
```

## 8. Advantages and disadvantages

**Advantages**

- Shows causality and latency across teams
- Standard formats avoid backend lock-in

**Disadvantages**

- Requires propagation in every hop, including messaging
- Storage cost drives sampling

## 9. Design considerations

- Decide whether to trust external `traceparent`; at a public edge, starting a new trace is safer.
- Redact sensitive attributes in the collector.
- Bound the export queue and drop on overflow.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| One service drops the header | The trace breaks in two; test propagation in CI |
| Hand-built HTTP clients | Auto-instrumentation is lost; use Spring's injected builders |
| 100% sampling at high volume | Cost; use tail sampling |

## 11. When to use and when not to use

**Good fit**

- Request paths crossing three or more services

**Poor fit or caution**

- A single service, where a profiler tells you more

## 12. Related practical labs

- [Lab 11 – Distributed Tracing](../../labs/11-distributed-tracing/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Correlation ID or trace ID?**<br/>Use both: a business reference for people and a technical ID for tooling.
2. **How do you keep all error traces at 1% sampling?**<br/>Tail sampling in the collector.
3. **Traces end at the gateway. Why?**<br/>Missing propagation, a client built outside the instrumented builder, or a different propagation format.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
