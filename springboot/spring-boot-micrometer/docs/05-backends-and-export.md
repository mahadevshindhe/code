# 05. Backends and Export Topologies

## 1. Registry per backend

Adding a registry is a **dependency plus properties**. No code changes.

| Backend | Artifact | Model | Typical properties |
|---|---|---|---|
| Prometheus / Mimir / Thanos / VictoriaMetrics | `micrometer-registry-prometheus` | Pull | `management.prometheus.metrics.export.*` |
| OpenTelemetry Collector (any OTLP vendor) | `micrometer-registry-otlp` | Push | `management.otlp.metrics.export.url`, `.step`, `.headers` |
| Datadog | `micrometer-registry-datadog` | Push | `management.datadog.metrics.export.api-key` |
| AWS CloudWatch | `micrometer-registry-cloudwatch2` | Push | `management.cloudwatch.metrics.export.namespace` |
| Azure Monitor | `micrometer-registry-azure-monitor` | Push | connection string |
| New Relic, Dynatrace, Elastic, InfluxDB, Graphite, StatsD... | `micrometer-registry-*` | Push | vendor-specific |

Several registries can run **at once**. Boot wraps them in a `CompositeMeterRegistry`. This app has two:
Prometheus (on) and OTLP (off by default, `OTLP_METRICS_EXPORT=true` to enable).

## 2. Reference topologies

### A. Prometheus pull (classic Kubernetes)
```
 pod ── /actuator/prometheus ◄── scrape ── Prometheus (per cluster) ── remote_write ──► Mimir/Thanos (global, long-term)
                                                                              ▲
                                                                      Grafana ┘
```
- Discovery through `ServiceMonitor`/`PodMonitor` (Prometheus Operator) or pod annotations.
- Scrape on the **management port**, not exposed through the ingress.
- Short-lived jobs: Pushgateway (`management.prometheus.metrics.export.pushgateway.*`), carefully, since stale
  series persist.

### B. OTLP push through the OpenTelemetry Collector (vendor-neutral hub)
```
 app ── OTLP (metrics, traces, logs) ──► OTel Collector (agent/daemonset) ──► gateway collector ──► vendor A / vendor B
                                           batch, memory_limiter,             tail_sampling,
                                           k8sattributes, filter              routing, redaction
```
- One egress point, one place for **redaction, sampling, routing and fan-out**. Switching vendors is a collector
  config change.
- Set `management.otlp.metrics.export.step` to match the backend's resolution (30s-60s).
- `aggregation-temporality`: `cumulative` (Prometheus-style backends) vs `delta` (Datadog, Dynatrace, some
  SaaS). Pick what the backend expects.

### C. Hybrid (common during migrations)
Keep the Prometheus scrape for existing dashboards and alerts, *and* push OTLP traces plus metrics to the new
platform. Compare both for a release cycle, then retire one. No application code changes.

## 3. The local stack in this repo

```bash
docker compose -f infra/compose.yaml up -d      # Prometheus :9090, Grafana+Tempo+Loki+Collector :3000/:4318
OTLP_TRACES_EXPORT=true ./mvnw spring-boot:run  # traces → collector → Tempo
```
- Prometheus scrapes `host.docker.internal:8080/actuator/prometheus` (`infra/prometheus.yml`), with exemplar storage
  on.
- `infra/alert-rules.yml` has example SLO recording rules and burn-rate alerts built from this app's meters.
- Grafana (`admin`/`admin`) → Explore → Tempo shows traces like `http post /orders` → `charge card`.

## 4. Operational characteristics to plan for

| Topic | Guidance |
|---|---|
| **Scrape/step interval** | 15-30s for services; aligning step and scrape avoids aliasing. `rate()` windows ≥ 4× the interval |
| **Memory** | Each series costs memory in the app (small) and in the TSDB (large). Histograms multiply series by bucket count |
| **Payload size** | `/actuator/prometheus` with ~5k series ≈ 500 KB-1 MB per scrape. Watch scrape duration |
| **Restart behaviour** | Cumulative counters reset to 0; `rate()` handles resets. Gauges simply restart |
| **Export failure** | Push registries log and drop the step; size the collector for HA (≥2 replicas behind a load balancer) |
| **Clock** | Push registries timestamp at publish; skewed clocks give misleading graphs |
| **Security** | TLS + auth headers to the collector (`management.otlp.metrics.export.headers`); mTLS or network policy for scrapes |

## 5. Selecting a backend: decision criteria

1. **Existing estate.** Reuse what on-call engineers already know; the dashboards and alerts are the real asset.
2. **Cardinality pricing.** SaaS vendors bill per active series or custom metric. Model cost *before* enabling
   histograms on every timer.
3. **Retention and downsampling.** Capacity planning needs 13 months; incident debugging needs high resolution for
   about 2 weeks.
4. **Correlation.** Can you go metric → exemplar → trace → logs in one UI?
5. **Multi-region / multi-tenant.** Global query view (Thanos/Mimir) vs per-region isolation.
6. **Lock-in.** OTLP in and out keeps an exit door open.

Next: [06. Naming, tags and cardinality](06-naming-tags-cardinality.md)
