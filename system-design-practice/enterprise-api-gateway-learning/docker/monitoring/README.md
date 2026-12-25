# Monitoring Baseline

| File | Used by | Purpose |
|---|---|---|
| `prometheus.yml` | Lab 13 | Scrape configuration; Labs 09 and 10 have their own |
| `alerts.yml` | Labs 10, 13 | Baseline alert rules |
| `grafana/provisioning/` | Labs 10, 13 | Data source and dashboard provider; the dashboards are in `labs/10-observability/dashboards` |
| `otel-collector.yaml` | Labs 11, 13 | OTLP receiver, redaction, Jaeger export |

Prometheus scrapes the management port 9000 of each service.

```mermaid
flowchart LR
  S["Gateway and services :9000"] --> P["Prometheus"] --> G["Grafana"]
  S -->|"OTLP"| O["Collector"] --> J["Jaeger"]
```

Alert thresholds are starting values. Derive the final ones from the service objectives, as described in [Metrics](../../docs/observability/metrics.md).
