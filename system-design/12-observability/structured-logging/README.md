# Structured Logging

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **structured log** is an event with named fields instead of a sentence for people to read.

```
Text:        2026-12-23 07:48:35 INFO Order 42 paid, 1999 cents
Structured:  {"message":"Order paid","orderId":"42","amountCents":1999,"traceId":"73f9f6..."}
```

With the first, "all orders above 10 €" requires a regular expression that breaks at the next wording change. With the second it is a query.

```mermaid
flowchart LR
    A["Application<br/>JSON to stdout"] --> N["Node agent or<br/>Collector"] --> P["Parse, mask,<br/>drop, route"] --> S[("Log store")]
    P --> AR[("Cheap archive")]
    S --> Q["Search, dashboards"]
```

The application writes to **standard output** and knows nothing about the destination. The platform does the transport, so a slow log store cannot slow down requests.

## 2. Why It Matters for an Architect

- **Logs are the last witness.** The container is gone, the log remains.
- **Field names are a contract between teams.** `orderId`, `order_id` and `order` in three services make a joint search impossible.
- **Logs are often the largest observability cost**, and nobody owns them.
- **They are a data protection risk.** Personal data in logs is copied, kept for years and visible to many people.

## 3. Scenario: Structured Logs with Spring Boot

One property is enough. Boot supports `ecs` (Elastic), `gelf` (Graylog) and `logstash`:

```yaml
logging.structured.format.console: ecs
```

Add facts as **fields**, not inside the text:

```java
log.atInfo()
   .addKeyValue("orderId", order.id())
   .addKeyValue("amountCents", order.amountCents())
   .log("Order paid");
```

Output from a test (shortened):

```json
{"@timestamp":"2026-12-23T07:48:35.694Z","log":{"level":"INFO","logger":"demo.C"},
 "service":{"name":"checkout","version":"1"},"message":"Order paid",
 "traceId":"73f9f63d8a2c99283ecf0b1bacdc1ec4","spanId":"a639c9e22f7ec573",
 "orderId":"42","amountCents":1999}
```

- The **message stays constant**. You can count "Order paid" and group by it.
- `amountCents` stays a number, so the store can calculate with it.
- `traceId` and `spanId` appear by themselves when tracing is active.
- Exceptions become `error.type`, `error.message` and `error.stack_trace` in **one** event instead of 60 separate lines.

Keep readable text for local development: set the format only in the profiles that run on the platform.

## 4. Scenario: Following One Request

```mermaid
sequenceDiagram
    participant G as Gateway
    participant O as Orders
    participant P as Payments
    G->>O: traceparent: 73f9f6...
    Note over O: every log line has traceId 73f9f6
    O->>P: traceparent: 73f9f6...
    Note over P: same traceId
    P-->>O: 500
    O-->>G: error response contains the traceId
```

Search for the trace ID, and all services' lines appear in order. Return the ID in [error responses](../../02-networking-and-apis/rest-api-design), so that support can work with it.

For values that belong on every line of a request, use the **MDC**:

```java
try (var ignored = MDC.putCloseable("tenantId", tenantId)) {
    chain.doFilter(request, response);
}
```

`putCloseable` removes the value at the end. If it stays, the next request on the same pooled thread is logged under the wrong tenant.

**The MDC is a `ThreadLocal`.** In a test, a line written by an `@Async` method had **no** `traceId`. One bean repairs this for Boot's task executors:

```java
@Bean
TaskDecorator contextPropagatingTaskDecorator() {
    return new ContextPropagatingTaskDecorator();
}
```

It transfers trace context. Your own MDC keys need a registered `ThreadLocalAccessor`, or should be passed as arguments.

## 5. What to Log, and at Which Level

| Level | Meaning | Example |
|---|---|---|
| `ERROR` | Something failed and **someone should look** | Payment could not be saved |
| `WARN` | Unexpected but handled | Retry succeeded, fallback used |
| `INFO` | Business and lifecycle events | Order paid, service started |
| `DEBUG` | For diagnosis; off in production | Chosen discount rule |

A customer who enters a wrong password is not an `ERROR`. If errors happen in normal operation, nobody looks at them any more.

**Log at boundaries:** one event at the end of each request, with the result and duration, says more than ten lines along the way. This is sometimes called a *canonical log line* or *wide event*:

```json
{"message":"request finished","route":"/checkout/{id}","status":200,"durationMs":184,
 "tenantId":"t-7","orderId":"42","paymentProvider":"acme","retries":1,"cacheHit":false}
```

**Log an exception once**, where it is handled. "Log and rethrow" at five levels produces five stack traces for one fault.

## 6. Scenario: The Password in the Log

A developer logs the complete request for debugging. Weeks later, passwords and card numbers are found in the log store, in its backups and at a cloud provider.

```mermaid
flowchart LR
    C["1. Code<br/>do not log it"] --> T["2. Types<br/>mask in toString"] --> L["3. Pipeline<br/>mask patterns"] --> A["4. Store<br/>access rights, retention"]
```

A type that cannot be printed is the most reliable protection:

```java
public record CardNumber(String value) {
    @Override
    public String toString() {
        return "****" + value.substring(Math.max(0, value.length() - 4));
    }
}
```

This protects `toString`, not JSON serialization. A record *without* this override prints every field.

| Never log | Instead |
|---|---|
| Passwords, tokens, session IDs, API keys | Nothing, or a key ID |
| Card numbers | Last four digits |
| Names, e-mail addresses, health data | An internal ID |
| Complete request bodies | Selected fields |

**Log injection:** user input with line breaks can forge text log entries. JSON escapes them, another reason for structured output.

## 7. Scenario: The Log Bill

```
2,000 requests/s × 5 lines × 500 bytes = 5 MB/s = 432 GB per day
```

| Measure | Effect |
|---|---|
| One event per request instead of five lines | Up to −80 % |
| Do not log health checks | Small services: often a surprising share |
| Sample successful requests, keep all errors | Strong, but totals must then come from metrics |
| Hot storage for 7 to 14 days, then a cheap archive | Large saving in storage |
| Turn frequent log lines into a metric | A counter costs the same at any traffic |

If you count log lines to draw a chart, you probably want a [metric](../metrics-micrometer-prometheus).

> **Code:** [`CapacityEstimator`](../../01-fundamentals/back-of-the-envelope-estimation/src/main/java/com/sysdesign/estimation/CapacityEstimator.java) does this kind of estimate.

## 8. Operational and Audit Logs Are Different

| | Operational log | Audit log |
|---|---|---|
| Purpose | Diagnosis | Proof of who did what |
| Loss of an entry | Acceptable | Not acceptable |
| Sampling | Fine | Never |
| Retention | Days to weeks | Set by law or contract |
| Changeable | Does not matter | Append-only, separate access |

Write audit events to a table in the **same transaction** as the change, or through an [outbox](../../06-messaging-and-streaming/transactional-outbox). `log.info` is not an audit system.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| JSON vs text | Searchable; hard to read in a terminal | Convenient locally; fragile parsing |
| stdout vs direct shipping | Simple, decoupled; needs an agent | No agent; couples the app to the log system |
| Synchronous vs asynchronous appender | Nothing lost; can slow requests | Fast; events lost in a crash or when the queue is full |
| Index all fields vs few labels | Quick free search; expensive (Elasticsearch) | Cheap; slower full-text search (Loki) |
| Log everything vs sample | Complete; expensive | Affordable; rare cases may be missing |

## 10. Anti-patterns

- **String concatenation:** `log.debug("Cart " + cart)` builds the text even when `DEBUG` is off.
- **Variables in the message**, so that every event looks different.
- **`e.printStackTrace()`** or `log.error(e.getMessage())` without the exception.
- **Log and rethrow.**
- **Different field names per team.**
- **Logging in tight loops.**
- **`DEBUG` permanently on in production.**
- **Log files inside the container.** They fill the disk and vanish with it.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| JSON output | `logging.structured.format.console` |
| Additional or renamed fields | `logging.structured.json.add.*`, `.rename.*`, `.exclude` |
| Shorter stack traces | `logging.structured.json.stacktrace.max-length`, `.root: first` |
| Change a level while running | Actuator `loggers` endpoint (protect it) |
| Logs through OTLP | `management.opentelemetry.logging.export.otlp.endpoint` plus the OpenTelemetry Logback appender |

```yaml
logging:
  structured:
    format.console: ecs
    ecs.service.environment: production
    json:
      add:
        team: checkout
      stacktrace:
        root: first
        max-length: 4096
```

## 12. Design Checklist

- [ ] All services write JSON to stdout
- [ ] Field names are agreed and documented
- [ ] `service.name`, version, environment and `traceId` are on every line
- [ ] The trace ID survives thread changes, tested with `@Async`
- [ ] Messages are constant, facts are fields
- [ ] `ERROR` means someone should act
- [ ] Sensitive types mask themselves; the pipeline masks again
- [ ] Volume per service is measured and has a budget
- [ ] Retention is defined per type of log
- [ ] Audit events are stored separately and reliably

---

## 13. Interview Questions

1. **What is the advantage of structured logs?**
   Fields can be filtered, grouped and calculated without fragile text parsing.

2. **How do you find all logs for one request across services?**
   Through a trace ID that travels in the `traceparent` header and is on every line.

3. **Why does the trace ID disappear in `@Async` code?**
   The MDC is a `ThreadLocal`. The context must be passed to the other thread, for example with a `TaskDecorator`.

4. **When is something `ERROR`, when `WARN`?**
   `ERROR` if someone should act. `WARN` if it was unusual but handled.

5. **How do you keep personal data out?**
   Do not log it, use types that mask themselves, mask again in the pipeline, and restrict access and retention.

6. **Logs or metrics?**
   Metrics for amounts and trends, because their cost does not grow with traffic. Logs for the details of single events.

7. **The log bill has tripled. What do you do?**
   Measure per service and message, combine lines into one event, sample successes, replace counts with metrics and shorten hot retention.

8. **Can logs serve as an audit trail?**
   No. They may be lost, sampled or changed. Audit data needs transactional, append-only storage.

---

## 14. References

- Spring Boot reference, *Structured Logging* (docs.spring.io)
- Elastic Common Schema (elastic.co/guide)
- OpenTelemetry, *Logs Data Model* and *Semantic Conventions* (opentelemetry.io)
- Adam Wiggins, *The Twelve-Factor App*, factor XI, *Logs* (12factor.net)
- OWASP Cheat Sheet Series, *Logging*
- Charity Majors, Liz Fong-Jones and George Miranda, *Observability Engineering* (2022)
