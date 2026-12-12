# 07. Solution Architect's Playbook

How to turn Micrometer from "a library" into an **observability capability**: what to measure, how to standardise it,
how to alert on it, and how to keep its cost under control.

## 1. What to measure: three lenses

| Lens | For | Signals | Micrometer source |
|---|---|---|---|
| **RED** (requests) | Every service endpoint/consumer | **R**ate, **E**rrors, **D**uration | `http.server.requests`, `payment.charge` (count, `error`/`outcome` tags, histogram) |
| **USE** (resources) | Pools, queues, threads, CPU | **U**tilisation, **S**aturation, **E**rrors | `hikaricp.connections.*`, `executor.*`, `jvm.threads.*`, `orders.in.flight` |
| **Business KPIs** | Product and operations | Orders/min, decline rate, basket value | `orders.placed`, `orders.failed`, `orders.amount` |

Google's four golden signals (latency, traffic, errors, saturation) map onto RED + USE.

**Rule:** every service ships RED for each inbound and outbound dependency, USE for each bounded resource, and at
least one business KPI that would page someone if it fell to zero.

## 2. From metrics to SLOs

1. **SLI**: a ratio of good events to valid events, built from meters.
   - Availability: `non-5xx / all` from `http_server_requests_seconds_count`
   - Latency: `requests ≤ 250ms / all` from the **SLO bucket** `le="0.25"` (that's why
     `management.metrics.distribution.slo` is configured)
2. **SLO**: target over a window, e.g. 99.9% over 30 days → error budget = 0.1%.
3. **Alert on burn rate**, not on thresholds:

| Window (long / short) | Burn rate | Budget consumed | Action |
|---|---|---|---|
| 1h / 5m | 14.4× | 2% | Page |
| 6h / 30m | 6× | 5% | Page |
| 3d / 6h | 1× | 10% | Ticket |

The recording rules and a fast-burn alert are in [`infra/alert-rules.yml`](../infra/alert-rules.yml).

**Design implication:** SLO buckets must be defined **in the app** (`serviceLevelObjectives(...)`) before you can
alert on them. Capture SLO targets during design, not after go-live.

## 3. Reference architecture: platform vs product responsibilities

```
┌──────────────────────── Platform team (shared starter / BOM) ────────────────────────┐
│  • internal "observability-starter": registries, common tags, MeterFilters,           │
│    ObservationPredicates (actuator/health), cardinality caps, security of endpoints   │
│  • naming standard + metric catalogue (ObservationDocumentation → generated docs)     │
│  • Collector config: sampling, redaction, routing; dashboards-as-code; SLO templates  │
└───────────────────────────────────────────────────────────────────────────────────────┘
┌──────────────────────── Product teams ────────────────────────────────────────────────┐
│  • business meters + Observations with conventions                                    │
│  • SLO definitions per user journey; runbooks linked from alerts                     │
│  • unit tests asserting the meters their alerts depend on                             │
└───────────────────────────────────────────────────────────────────────────────────────┘
```

`MetricsConfig` in this repo is a small model of what belongs in the platform starter.

## 4. Key architecture decisions (write ADRs for these)

| Decision | Options | Default recommendation |
|---|---|---|
| Instrumentation API | Micrometer / OTel API / agent | Micrometer Observation (Spring-native); OTel agent only where code can't change |
| Metrics transport | Prometheus pull / OTLP push | Pull inside k8s with Prometheus; OTLP via collector for SaaS or multi-cloud |
| Percentiles | client-side / histograms / SLO buckets | Histograms on key endpoints, SLO buckets everywhere, no client-side percentiles |
| Trace sampling | head / tail | High head sampling + tail sampling at the collector |
| Propagation | W3C / B3 | W3C; run both during migration from B3 |
| Multi-tenancy | tenant tag / tier tag / separate pipelines | `tenant.tier` tag; tenant id in traces and logs only |
| Endpoint exposure | public / management port / mTLS | Separate management port + network policy |
| Retention | raw / downsampled | 15 days raw, 13 months at 5-minute resolution |

## 5. Cost model (do this before rollout)

```
active_series ≈ Σ_meters ( Π tag_values × (histogram ? buckets : 1) ) × replicas
```

Levers, in order of impact:
1. Remove unbounded tags (×1000 effects).
2. Turn on histograms only where an SLO or alert needs them; bound them with min/max expected values.
3. Deny unused meter families (`MeterFilter.denyNameStartsWith`, `management.metrics.enable.<prefix>=false`).
4. Increase the step/scrape interval for low-value services.
5. Downsample/aggregate at the collector or with recording rules.

Measure it: `count({__name__=~".+", application="order-service"})` in Prometheus, or the vendor's usage
page, per release.

## 6. Anti-patterns seen in real systems

| Anti-pattern | Consequence | Fix |
|---|---|---|
| User/order/request id as tag | TSDB out of memory, bill explosion | High-cardinality key value (span) or logs |
| Raw path as `uri` tag (`/orders/123`) | One series per id | Use templates; Boot does this by default for MVC |
| Averaging p99 gauges across pods | Mathematically wrong latency | Histograms + `histogram_quantile` |
| Gauge for a total count | Restarts corrupt the rate | Counter |
| Registering meters inside the hot path with new builders per call and dynamic names | Map churn, garbage | Register once; `MeterProvider` for dynamic tags |
| Gauge function hitting the database | Scrape timeouts, DB load | Cache the value; refresh on a schedule |
| `management.endpoints.web.exposure.include=*` in prod | Info leak (env, heapdump!) | Allow-list endpoints, separate port |
| Alerting on CPU > 80% | Noise; not user-visible | Alert on SLO burn; CPU for capacity dashboards |
| `@Timed` on a method called through `this` | Silently not recorded | Call through the bean, or use the programmatic API |
| Disabling tracing export to "turn off" the collector (Boot 4) | No traceIds in logs | Disable only `management.otlp.tracing.export.enabled` |

## 7. Production readiness checklist

**Instrumentation**
- [ ] RED for all inbound endpoints and outbound clients (built from `RestClient.Builder`/`WebClient.Builder`)
- [ ] USE for DB pool, executors, caches, message consumers (lag)
- [ ] Business KPI meters with tests
- [ ] Long-running jobs use `LongTaskTimer`

**Governance**
- [ ] Common tags: application, region (environment/version from the platform)
- [ ] Cardinality caps (`MeterFilter.maximumAllowableTags`, `max-uri-tags`)
- [ ] Actuator/health excluded from observations
- [ ] Naming standard followed; descriptions set

**SLOs and alerting**
- [ ] SLO buckets configured for the latency SLI
- [ ] Burn-rate alerts with runbook links
- [ ] Dashboards as code (Grafana JSON/Jsonnet) versioned with the service

**Tracing and correlation**
- [ ] W3C propagation through gateways, queues and async boundaries
- [ ] Sampling strategy documented; errors always kept (tail sampling)
- [ ] traceId in every log line; exemplars on latency histograms

**Security and operations**
- [ ] Management port not internet-facing; scrape authenticated or network-restricted
- [ ] No PII in tags, span attributes or baggage
- [ ] Collector HA; export failure alerts (`otelcol_exporter_send_failed_*`)
- [ ] Active-series budget per service, reviewed each release

## 8. Useful PromQL for this service

```promql
# Throughput by channel
sum by (channel) (rate(orders_placed_orders_total[5m]))

# Decline ratio
sum(rate(orders_failed_total{reason="payment_declined"}[5m])) / sum(rate(orders_placed_orders_total[5m]) + rate(orders_failed_total[5m]))

# p95 payment latency, by method, across all pods
histogram_quantile(0.95, sum by (le, payment_method) (rate(payment_charge_seconds_bucket[5m])))

# Average order value
rate(orders_amount_usd_sum[15m]) / rate(orders_amount_usd_count[15m])

# % of HTTP requests under 250ms (SLO bucket)
sum(rate(http_server_requests_seconds_bucket{le="0.25"}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))

# Low stock
inventory_stock_level_units < 10
```

> `payment_charge_seconds_bucket` exists because `application.yml` turns on
> `management.metrics.distribution.percentiles-histogram.payment.charge`. Observation timers have no histogram by default.

Next: [08. Testing instrumentation](08-testing-instrumentation.md)
