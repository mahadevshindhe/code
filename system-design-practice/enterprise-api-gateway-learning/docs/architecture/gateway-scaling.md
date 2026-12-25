# Gateway Scaling

## 1. What is the concept?

Increasing gateway throughput by adding instances, tuning per-instance resources, or removing work from the request path.

## 2. Why is it required?

Gateway load is the sum of all products' load. Peaks correlate during campaigns, salary days or market events.

## 3. Business problem it solves

It keeps campaigns and seasonal peaks from becoming outages, without paying for peak capacity all year.

## 4. Architecture and design

First identify the bound resource:

| Bound by | Signs | Response |
|---|---|---|
| CPU | TLS handshakes, JWT verification, transformation | Scale out, reuse connections, simplify filters |
| Connections | Pool pending-acquire grows, low CPU | Fix slow upstreams, tune pools, bulkhead |
| Memory | Large bodies, buffering for retries | Stream, limit body size |
| Shared store | Redis latency dominates | Local pre-checks, cluster, coarser counters |

Horizontal scaling helps only the first case reliably.

## 5. How it works internally

Little's Law gives the concurrency: `in-flight = throughput × latency`. At 2,000 requests/s and 50 ms, the gateway holds 100 requests. If an upstream slows to 2 s, it holds 4,000 at the same traffic. Capacity problems at the gateway are therefore often latency problems elsewhere.

In Spring Cloud Gateway, watch the Reactor Netty pool metrics for active, idle and pending connections.

## 6. Real-world enterprise example

A ticketing site autoscaled gateways on CPU. During an on-sale, a slow seat service exhausted connection pools while CPU stayed at 30%, so nothing scaled. They added a per-route concurrency limit and scaled on in-flight requests.

## 7. Architecture diagram

```mermaid
flowchart LR
  T["Arrival rate 2000/s"] --> L1["Upstream 50 ms"] --> I1["100 in flight"]
  T --> L2["Upstream 2 s"] --> I2["4000 in flight"]
  I2 --> P["Pool exhausted<br/>while CPU is idle"]
```

## 8. Advantages and disadvantages

**Advantages**

- Stateless tiers scale nearly linearly on CPU-bound work
- Autoscaling follows demand

**Disadvantages**

- JVM warm-up makes new instances slow at first
- More instances mean more connections to every upstream and to Redis

## 9. Design considerations

- Autoscale on in-flight requests or latency as well as CPU.
- Pre-scale for known events; reactive scaling lags by minutes.
- Check downstream limits: 20 gateways × 500 pooled connections is 10,000.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Load-testing with instant mock upstreams | Results say nothing about real concurrency; inject latency |
| Unlimited pending requests | Queues hide overload until memory runs out; bound them |
| Scaling the gateway to fix a slow service | Increases pressure on the service |

## 11. When to use and when not to use

**Good fit**

- Scale out for CPU-bound edge work
- Scale up when per-instance overhead or licence dominates

**Poor fit or caution**

- Do not scale before finding the bound resource

## 12. Related practical labs

- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)
- [Lab 03 – Redis Rate Limiting](../../labs/03-redis-rate-limiting/README.md)
- [Lab 10 – Observability](../../labs/10-observability/README.md)

## 13. Interview questions

1. **CPU is 30% but latency is climbing. Why?**<br/>Requests wait on connections; check pool pending and upstream latency.
2. **Size a gateway for 5,000 requests/s at 80 ms.**<br/>400 in flight on average; add peak factor and zone-loss headroom, then confirm by load test.
3. **What limits linear scaling?**<br/>Shared stores, upstream connection counts and uneven connection balancing.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
