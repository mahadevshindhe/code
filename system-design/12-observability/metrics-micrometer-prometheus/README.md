# Metrics with Micrometer and Prometheus

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **metric** is a number over time with a name and labels. **Micrometer** is the Java API you instrument with. **Prometheus** collects and stores the values and answers queries in PromQL.

```mermaid
flowchart LR
    C["Your code"] --> M["Micrometer<br/>MeterRegistry"] --> E["/actuator/prometheus"]
    P["Prometheus"] -->|"scrapes, e.g. every 15 s"| E
    P --> DB[("Time series")]
    DB --> G["Grafana"]
    DB --> A["Alert rules"] --> AM["Alertmanager"]
```

```
shop_checkout_total{outcome="paid", instance="pod-1"}   11
└── name ──────────┘└── labels ─────────────────────┘   └ value
```

**Each combination of label values is a separate time series.** This one sentence explains most cost and memory problems.

| Type | Behaviour | Use for | Typical query |
|---|---|---|---|
| **Counter** | Only rises | Requests, errors | `rate(x_total[5m])` |
| **Gauge** | Goes up and down | Queue length, connections | The value itself |
| **Timer** (histogram) | Distribution of durations | Latency | `histogram_quantile(...)` |
| **Distribution summary** | Distribution of other sizes | Payload bytes | Like timer |

## 2. Why It Matters for an Architect

- **Metrics are the cheapest signal.** Their cost depends on the number of series, not on traffic.
- **They are the basis for alerts, autoscaling and [SLOs](../slo-sli-and-alerting).**
- **Names and labels are an API.** Dashboards and alerts of other teams depend on them.
- **One careless label can bring down monitoring for everyone.**

## 3. What to Measure

| Method | For | Signals |
|---|---|---|
| **RED** | Services | **R**ate, **E**rrors, **D**uration |
| **USE** | Resources | **U**tilisation, **S**aturation, **E**rrors |
| **Four golden signals** | Overall | Latency, traffic, errors, saturation |
| **Business** | The purpose of the system | Orders per minute, payment success rate |

```mermaid
flowchart TB
    B["Business: orders per minute"] --> R["RED per service<br/>rate, errors, duration"]
    R --> D["RED per dependency<br/>database, HTTP clients"]
    R --> U["USE per resource<br/>CPU, heap, pools, queues"]
```

Business metrics find faults that technical ones miss. If orders fall to zero while every response is a quick 200, the "Buy" button is broken.

Boot supplies much of this without code:

| Metric in Prometheus | Shows |
|---|---|
| `http_server_requests_seconds` | RED for your endpoints |
| `http_client_requests_seconds` | RED for calls to others |
| `hikaricp_connections_active`, `_pending` | Connection pool use and waiting |
| `jvm_memory_used_bytes`, `jvm_gc_pause_seconds` | Heap and GC |
| `process_cpu_usage` | CPU |

## 4. Scenario: Your Own Business Metrics

```java
@Component
class CheckoutMetrics {
    private final MeterRegistry registry;
    private final Timer paymentTimer;

    CheckoutMetrics(MeterRegistry registry, OrderQueue queue) {
        this.registry = registry;
        this.paymentTimer = Timer.builder("shop.payment.duration")
                .description("Time to charge a card")
                .publishPercentileHistogram()
                .serviceLevelObjectives(Duration.ofMillis(300), Duration.ofSeconds(1))
                .register(registry);
        Gauge.builder("shop.orders.waiting", queue, OrderQueue::size).register(registry);
    }

    void checkoutFinished(Outcome outcome) {
        registry.counter("shop.checkout", "outcome", outcome.name().toLowerCase()).increment();
    }

    <T> T timePayment(Supplier<T> call) { return paymentTimer.record(call); }

    enum Outcome { PAID, DECLINED, ERROR }
}
```

Exported in a test as:

```
shop_checkout_total{outcome="paid"} 11.0
shop_orders_waiting 3.0
shop_payment_duration_seconds_count 11
```

- Micrometer converts names: dots become underscores, and units and `_total` are added. Use dots in code.
- Label values come from an **enum**, so their number is limited.
- A gauge holds only a **weak reference** to its object. If nothing else keeps the object alive, the value becomes `NaN`.
- Separate "declined" (a normal business result) from "error" (our fault). Only one belongs in an alert.

To get a metric *and* a span from one instrumentation, use the Observation API in [Distributed Tracing](../distributed-tracing-opentelemetry#7-instrument-once-the-observation-api).

## 5. Scenario: The Label That Killed Prometheus

Someone adds `userId` as a label. The number of series explodes, and Prometheus runs out of memory during the next incident.

A latency histogram in the test application had **69 bucket series** for *one* endpoint and one status. So:

```
69 buckets × 50 endpoints × 4 statuses × 20 pods  =     276,000 series
the same with 10,000 active users as a label      = 2,760,000,000 series
```

| Good label | Bad label |
|---|---|
| `outcome`, `status`, `method` | User, order or session ID |
| `uri="/checkout/{id}"` (template) | `uri="/checkout/42"` |
| `provider="acme"` | Error message |
| `region`, `version` | Timestamp, IP address |

```mermaid
flowchart TB
    Q{"Can you list all<br/>values on one page?"} -->|yes| L["Label"]
    Q -->|no| X{"Need it for<br/>diagnosis?"}
    X -->|yes| T["Trace attribute or log field"]
    X -->|no| N["Leave it out"]
```

Spring uses the URI *template* for its own metrics. The danger is in custom labels, and in HTTP clients called with ready-made URLs: use `uri("/orders/{id}", id)`, not string concatenation.

A safety net in the application:

```java
@Bean
MeterFilter limitCustomTags() {
    return MeterFilter.maximumAllowableTags("shop.checkout", "outcome", 10, MeterFilter.deny());
}
```

Also set `sample_limit` in the Prometheus scrape configuration, and watch `scrape_samples_scraped` for each service.

## 6. Scenario: Percentiles That Lie

Two pods report their own p99:

| Pod | Requests | p99 |
|---|---|---|
| A | 9,900 | 100 ms |
| B (faulty) | 100 | 5,000 ms |

The average of both is 2,550 ms. That is not the p99 of the service, and neither is any other calculation from these two numbers. **Percentiles cannot be combined. Histogram buckets can be added.**

```yaml
management.metrics.distribution:
  percentiles-histogram.http.server.requests: true    # buckets: can be combined
  slo.http.server.requests: 300ms                     # adds an exact boundary at 300 ms
```

```promql
histogram_quantile(0.99,
  sum by (le, uri) (rate(http_server_requests_seconds_bucket{job="checkout"}[5m])))
```

Do **not** use `management.metrics.distribution.percentiles` with several instances. It calculates percentiles inside each pod.

- The result is an **estimate** between bucket boundaries. For an SLO, count requests below an exact boundary (`le="0.3"`) instead.
- Aggregate with `sum by (le)` first, and apply `histogram_quantile` last.
- Buckets cost series. Enable them where you need percentiles, not for every timer.

> **Code:** [`LatencyStats`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/percentiles/LatencyStats.java) shows how the mean hides the tail.

## 7. PromQL You Need Daily

| Question | Query |
|---|---|
| Requests per second | `sum(rate(http_server_requests_seconds_count[5m]))` |
| Error ratio | `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))` |
| Average latency | `sum(rate(x_seconds_sum[5m])) / sum(rate(x_seconds_count[5m]))` |
| Threads waiting for a connection | `max by (instance) (hikaricp_connections_pending)` |
| Is a target unreachable? | `up == 0` |

- **`rate` first, then `sum`.** The other way round, a restarted pod looks like a drop in the counter and produces nonsense.
- The time window should be at least four times the scrape interval.
- **A series that does not exist is not zero.** Before the first error there is no 5xx series, so the ratio returns nothing. `absent()` finds missing metrics.

## 8. Pull or Push

| | Pull (Prometheus) | Push (OTLP) |
|---|---|---|
| Who starts | The monitoring system | The application |
| Is it alive? | `up` tells you | Silence is ambiguous |
| Short jobs, serverless | Difficult | Natural |
| Networks | Must reach the service | Only outgoing traffic |

For short batch jobs, push through OTLP or use the Pushgateway. In both cases record the **time of the last success**, and alert when it becomes too old.

Prometheus on one machine stores weeks of data. For years, or many clusters, add Thanos, Mimir or VictoriaMetrics.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Classic vs native histogram | Works everywhere; fixed buckets, many series | Precise and compact; newer, needs support in all tools |
| More labels vs fewer | Better analysis; multiplies cost | Cheap; coarse |
| Short vs long scrape interval | Finds short peaks; more data | Economical; misses peaks |
| Own operation vs managed service | Control; you are on call for it | No operation; price per series |
| Micrometer vs OpenTelemetry metrics API | Native in Spring | Neutral across languages; more setup |

## 10. Anti-patterns

- **IDs as labels.**
- **Averages for latency.**
- **Averaging percentiles.**
- **A gauge for something you count.** Between two scrapes, events disappear.
- **Showing a raw counter** instead of its `rate`.
- **Dashboards with 60 charts** that nobody reads. Start with RED for each service.
- **Alerts on every metric that exists.**
- **Measuring only the server.** The client sees timeouts that never arrive at the server.

## 11. Java / Spring Toolkit

```yaml
management:
  endpoints.web.exposure.include: health,prometheus
  metrics:
    tags:
      application: checkout
    distribution:
      percentiles-histogram.http.server.requests: true
      slo.http.server.requests: 300ms
```

| Need | Tool |
|---|---|
| Export | `spring-boot-starter-actuator` and `micrometer-registry-prometheus` |
| Change or drop metrics | `MeterFilter`, `management.metrics.enable.*` |
| Push through OTLP | `management.otlp.metrics.export.url` |
| Link charts to traces | Exemplars; `management.tracing.exemplars.include` |
| Test metrics | `SimpleMeterRegistry` |

> **Code:** [`TargetTrackingAutoscaler`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/autoscaling/TargetTrackingAutoscaler.java) shows a metric that controls the system. A wrong metric there means wrong scaling.

## 12. Design Checklist

- [ ] RED for every service and every dependency
- [ ] USE for pools, queues, CPU and memory
- [ ] At least one business metric per service
- [ ] Every label has a limited, known set of values
- [ ] Histograms are active for latency, with a boundary at the SLO
- [ ] No dashboard averages percentiles
- [ ] Series per service are measured and limited
- [ ] Names, units and labels follow a common convention
- [ ] The metrics endpoint is only reachable internally
- [ ] Monitoring is itself monitored, from outside

---

## 13. Interview Questions

1. **Counter, gauge or histogram?**
   Counter for events, gauge for a current state, histogram for distributions such as latency.

2. **What is cardinality?**
   The number of label combinations. Each is a series that costs memory, so unlimited values such as user IDs do not belong in labels.

3. **Why can percentiles not be averaged?**
   They carry no information about the distribution behind them. Add histogram buckets and calculate the percentile from the sum.

4. **Why `rate` before `sum`?**
   `rate` detects counter resets for each series. After summing, a restart looks like negative growth.

5. **RED or USE?**
   RED describes services from the caller's view, USE describes resources. Use RED to notice and USE to explain.

6. **Pull or push?**
   Pull also tells you whether the target is alive. Push suits short jobs and closed networks.

7. **How do you monitor a nightly batch job?**
   Record the time of the last success and the duration. Alert when the last success is too long ago, which also covers "never started".

8. **How do you compare metrics from 40 teams?**
   Common names and labels through a shared starter, and dashboards generated from a template.

---

## 14. References

- Prometheus documentation, *Metric and label naming*, *Histograms and summaries* (prometheus.io)
- Micrometer documentation, *Concepts* (docs.micrometer.io)
- Spring Boot reference, *Metrics* (docs.spring.io)
- Tom Wilkie, *The RED Method*; Brendan Gregg, *The USE Method*
- Google, *Site Reliability Engineering*, chapter 6, *Monitoring Distributed Systems*
- Julien Pivotto and Brian Brazil, *Prometheus: Up & Running* (2nd ed., 2023)
