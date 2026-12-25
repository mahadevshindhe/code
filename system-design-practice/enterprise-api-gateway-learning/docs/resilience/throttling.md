# Throttling

## 1. What is the concept?

Throttling slows or shapes traffic to a sustainable rate, by queuing, delaying or shedding. Rate limiting answers "has this client used its quota?"; throttling answers "can the system take this now?"

## 2. Why is it required?

Every client can be within quota while the total exceeds capacity. A plan with 1,000 clients at 10/s allows 10,000/s in theory.

## 3. Business problem it solves

Graceful degradation: during overload, checkout keeps working while recommendations are refused, which preserves revenue.

## 4. Architecture and design

| Technique | Effect | Example |
|---|---|---|
| Delay | Smooths bursts | APISIX `limit-req` with `burst` and `nodelay: false` |
| Concurrency cap | Bounds work in progress | APISIX `limit-conn`, Traefik `inFlightReq` |
| Load shedding | Rejects low priority early | Priority by route or client tier |
| Adaptive limit | Tracks latency | Gradient or AIMD algorithms |

Rate limits are per consumer; throttles are per system or resource.

## 5. How it works internally

Queuing converts excess rate into latency. Once arrival exceeds service rate the queue grows without bound, and clients time out while their requests still wait, so the system does work nobody reads. Bound the queue so the maximum wait is shorter than the client timeout, and reject with 503 beyond that.

## 6. Real-world enterprise example

A tax portal faced deadline-day peaks. Filing submissions kept their capacity, while document downloads were delayed and then shed with a friendly retry message. Filing completed normally at four times the usual traffic.

## 7. Architecture diagram

```mermaid
flowchart TD
  A["Incoming traffic"] --> Q{"Within client quota?"}
  Q -->|no| X["429"]
  Q -->|yes| C{"System capacity available?"}
  C -->|yes| S["Process"]
  C -->|"no, high priority"| W["Short bounded queue"] --> S
  C -->|"no, low priority"| Y["503 with Retry-After"]
```

## 8. Advantages and disadvantages

**Advantages**

- Keeps throughput stable in overload
- Protects the most valuable work

**Disadvantages**

- Queues add latency and memory use
- Priority schemes need business agreement

## 9. Design considerations

- Agree priority classes with product owners before the incident.
- Use 429 for a client's own excess and 503 for system overload.
- In non-blocking gateways a delay holds memory and a connection, so cap it.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Unbounded queues | Latency climbs until everything times out |
| Equal treatment for all routes | Critical traffic drowns; classify |
| Throttling health checks | The LB removes healthy instances |

## 11. When to use and when not to use

**Good fit**

- Predictable peaks, or fragile downstream systems
- Protecting a legacy system with fixed capacity

**Poor fit or caution**

- Not when elastic scaling is cheaper and fast enough

## 12. Related practical labs

- [Lab 03 – Redis Rate Limiting](../../labs/03-redis-rate-limiting/README.md)
- [Lab 06 – Apache APISIX](../../labs/06-apisix-api-gateway/README.md)

## 13. Interview questions

1. **Rate limiting or throttling?**<br/>Rate limiting enforces a client's contract; throttling protects system capacity.
2. **When is queuing harmful?**<br/>When the wait exceeds the client's deadline, since the work is wasted.
3. **How would you protect a mainframe limited to 200 transactions/s?**<br/>Concurrency cap and bounded queue at the edge, asynchronous intake for deferrable work.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
