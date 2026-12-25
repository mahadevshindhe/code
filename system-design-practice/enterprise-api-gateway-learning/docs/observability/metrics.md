# Gateway Metrics

## 1. What is the concept?

Numeric time series aggregated over many requests: rates, errors, durations and resource saturation.

## 2. Why is it required?

Logs explain one request; metrics show whether the system is healthy now and whether it is getting worse. Their cost depends on label combinations, not on traffic.

## 3. Business problem it solves

They make SLOs measurable and cut detection time from customer complaint to automated alert.

## 4. Architecture and design

Use **RED** (rate, errors, duration) per route and **USE** (utilisation, saturation, errors) per resource.

| Signal | Metric source |
|---|---|
| Requests by route | `spring.cloud.gateway.requests` timer |
| Limiter rejections | Status 429 by route |
| Breaker state | `resilience4j.circuitbreaker.state` |
| Pool saturation | Reactor Netty connection-provider metrics |
| JVM | Heap, GC pause, event-loop delay |

## 5. How it works internally

Micrometer records timers; Prometheus **pulls** them from `/actuator/prometheus`. Enable gateway metrics with `spring.cloud.gateway.server.webflux.metrics.enabled=true` and publish histogram buckets for percentiles.

Percentiles cannot be averaged across instances. Aggregate the buckets first:

```promql
histogram_quantile(0.95,
  sum by (le, routeId) (rate(spring_cloud_gateway_requests_seconds_bucket[5m])))
```

## 6. Real-world enterprise example

A platform alerted on CPU and missed an incident in which one route returned 503 at low CPU. It replaced 40 resource alerts with error-budget burn alerts on five customer journeys.

## 7. Architecture diagram

```mermaid
flowchart LR
  G["Gateways"] -->|"/actuator/prometheus"| P["Prometheus"]
  S["Services"] -->|"scrape every 15 s"| P
  P --> R["Recording and alert rules"]
  R --> AM["Alertmanager"]
  P --> GF["Grafana"]
```

## 8. Advantages and disadvantages

**Advantages**

- Cheap, fast and well suited to alerting
- Long retention for trends

**Disadvantages**

- No per-request detail
- High-cardinality labels can exhaust Prometheus

## 9. Design considerations

- Never label by user ID, raw path or correlation ID. Per-consumer labels are fine for hundreds, not millions.
- Alert on symptoms, and keep causes on dashboards.
- Keep actuator endpoints on a private management port.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Averages for latency | Hide the tail; use percentiles |
| Averaging percentiles over instances | Mathematically wrong; aggregate buckets |
| Raw URI as label | Series explosion; use route ID or template |

## 11. When to use and when not to use

**Good fit**

- Alerting, SLOs, capacity planning and canary analysis

**Poor fit or caution**

- Investigating a single request

## 12. Related practical labs

- [Lab 10 – Observability](../../labs/10-observability/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)

## 13. Interview questions

1. **Why can you not average p95 values?**<br/>Percentiles are not additive; combine histograms.
2. **What do you alert on first?**<br/>Error-budget burn rate on critical journeys.
3. **How do you estimate series count?**<br/>Multiply distinct values of each label, then by buckets and instances.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
