# Monitoring Baseline

| File | Used by | Purpose |
|---|---|---|
| `prometheus.yml` | Labs 09, 10, 13 | Scrape configuration |
| `alerts.yml` | Labs 10, 13 | Baseline alert rules |
| `grafana/provisioning/datasources/prometheus.yml` | Labs 10, 13 | Data source |
| `otel-collector.yaml` | Labs 11, 13 | OTLP receiver, redaction, Jaeger export |

Prometheus scrapes the management port 9000 of each service. A lab that does not contain a listed service shows its target as `down`. That is expected until each lab gets its own target list.

```mermaid
flowchart LR
  S["Gateway and services :9000"] --> P["Prometheus"] --> G["Grafana"]
  S -->|"OTLP"| O["Collector"] --> J["Jaeger"]
```

Alert thresholds are starting values. Derive the final ones from the service objectives, as described in [Metrics](../../docs/observability/metrics.md).
