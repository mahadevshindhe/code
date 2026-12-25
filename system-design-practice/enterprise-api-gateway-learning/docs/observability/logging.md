# Gateway Logging

## 1. What is the concept?

Recording discrete events with structured fields so that requests can be searched, correlated and audited.

## 2. Why is it required?

The gateway sees every external request, including those that never reach a service: 401, 404, 429 and 503.

## 3. Business problem it solves

Support can answer "what happened to my payment at 10:42?" and auditors can see who accessed what.

## 4. Architecture and design

Separate three streams with different retention and access:

| Stream | Content | Retention |
|---|---|---|
| Access log | One line per request | Weeks |
| Application log | Errors and decisions | Weeks |
| Audit log | Security-relevant actions | Per regulation, tamper-evident |

Required access fields: timestamp, trace ID, correlation ID, route ID, method, path template, status, duration, upstream duration, consumer ID.

## 5. How it works internally

Spring Boot writes structured JSON with `logging.structured.format.console` set to `ecs`, `logstash` or `gelf`. In a reactive gateway, a request moves between threads, so a plain `ThreadLocal` MDC loses its values. Micrometer context propagation (`spring.reactor.context-propagation=auto`) restores them.

Containers log to stdout, and a collector ships the lines. The gateway should not write to a remote log server on the request path.

## 6. Real-world enterprise example

A customer quoted a correlation ID from an error page. Support found the access line, saw `429` for the shared office IP, and changed that client's limit key within minutes.

## 7. Architecture diagram

```mermaid
flowchart LR
  G["Gateway<br/>JSON to stdout"] --> A["Log agent"]
  S["Services<br/>JSON to stdout"] --> A
  A --> F["Mask and filter"] --> L[("Log store")]
  F --> AU[("Audit store<br/>restricted")]
  L --> D["Search by trace ID"]
```

## 8. Advantages and disadvantages

**Advantages**

- Full detail for individual requests
- Evidence for security and support

**Disadvantages**

- Volume and cost grow with traffic
- Risk of storing sensitive data

## 9. Design considerations

- Never log `Authorization`, cookies, API keys or full card numbers.
- Log the path **template** or mask identifiers.
- Sample successful requests at high volume, and keep all errors.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Body logging in production | Personal data and memory cost; enable only per incident with masking |
| Unstructured messages | Searches rely on fragile patterns; emit fields |
| Trusting the client's correlation ID blindly | Log injection; validate format and length |

## 11. When to use and when not to use

**Good fit**

- Investigating specific requests, and audit

**Poor fit or caution**

- Alerting on rates, where metrics are cheaper
- Latency breakdown, where traces are better

## 12. Related practical labs

- [Lab 10 – Observability](../../labs/10-observability/README.md)
- [Lab 11 – Distributed Tracing](../../labs/11-distributed-tracing/README.md)

## 13. Interview questions

1. **Why does MDC fail in Spring Cloud Gateway?**<br/>Requests hop between event-loop threads; use Reactor context propagation.
2. **What do you log for a 429?**<br/>Consumer, route, limit applied and correlation ID.
3. **How do you keep cost under control?**<br/>Sample successes, drop health checks, tier the retention.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
