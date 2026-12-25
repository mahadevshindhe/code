# Bulkhead Pattern

## 1. What is the concept?

A bulkhead partitions resources (concurrency, connections, instances) so that exhaustion in one partition cannot sink the others.

## 2. Why is it required?

Routes in a gateway share event loops, pools and memory. One slow upstream can occupy all of them.

## 3. Business problem it solves

It keeps high-value capabilities available while a lower-value one is failing, and turns a platform outage into a partial degradation.

## 4. Architecture and design

| Level | Mechanism | Isolation |
|---|---|---|
| Request | Semaphore per route | Good, cheap |
| Thread | Pool per dependency | Strong for blocking code |
| Connection | Pool per upstream | Protects sockets |
| Deployment | Gateway per traffic class | Strongest, most expensive |

A semaphore fits non-blocking gateways. Thread pools suit blocking services.

## 5. How it works internally

A semaphore bulkhead has `maxConcurrentCalls` and `maxWaitDuration`. Size it with Little's Law: 100 requests/s × 0.2 s = 20 concurrent, plus headroom gives about 30. When latency rises to 3 s, demand becomes 300 in flight; the bulkhead admits 30 and rejects the rest immediately. The damage is capped at 30 slots.

A wait duration of zero is the correct default in an event-loop gateway.

## 6. Real-world enterprise example

A media company's image service stalled and took the login route with it, since both shared a pool. After setting a limit of 40 concurrent calls on images, the next stall produced missing thumbnails and no login failures.

## 7. Architecture diagram

```mermaid
flowchart LR
  G["Gateway capacity"] --> B1["Payments: 60 slots"]
  G --> B2["Orders: 40 slots"]
  G --> B3["Reports: 10 slots"]
  B1 --> P["Payment service"]
  B2 --> O["Order service"]
  B3 --> R["Report service, slow"]
  B3 -->|"slot 11"| X["503 immediately"]
```

## 8. Advantages and disadvantages

**Advantages**

- Caps the impact of a slow dependency
- Simple to reason about and test

**Disadvantages**

- Unused slots in one partition do not help another
- Limits need revision as traffic grows

## 9. Design considerations

- Protect the critical route by limiting the *others*, too.
- Limits are per instance: total concurrency is limit × instances.
- Export available permits as a metric and alert on saturation.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Same limit everywhere | Ignores differences in latency and value; size per route |
| Long wait duration | Recreates the queue the bulkhead should remove |
| Bulkhead without timeout | Slots leak to stuck calls |

## 11. When to use and when not to use

**Good fit**

- Shared gateways with upstreams of mixed reliability
- Dependencies with a hard concurrency limit

**Poor fit or caution**

- A single upstream, where the pool limit already does this

## 12. Related practical labs

- [Lab 04 – Resilience and Circuit Breaker](../../labs/04-resilience-and-circuit-breaker/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Bulkhead or rate limiter?**<br/>A bulkhead caps concurrency, a limiter caps rate. Only the first reacts to rising latency.
2. **How do you size one?**<br/>Peak rate × normal latency plus headroom, then load-test with injected latency.
3. **When is a separate gateway deployment the right bulkhead?**<br/>When traffic classes differ in criticality or trust, not only in latency.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
