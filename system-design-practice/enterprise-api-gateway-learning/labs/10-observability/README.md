# Lab 10 – Observability

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Make the gateway's health visible through structured logs, RED metrics and provisioned dashboards, and alert on user-visible symptoms.

### Business scenario

In the last incident, Meridian Pay learned about failed payments from social media. The operations team needs an alert within five minutes and a dashboard that leads to the failing route.

### Learning outcomes

- Produce structured logs with correlation data in a reactive gateway
- Publish gateway metrics with controlled cardinality
- Calculate error ratios and percentiles correctly in PromQL
- Provision dashboards and alerts from files

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 9090, 3000, 8080
- Lab 01

### Technologies

Spring Boot Actuator, Micrometer, Prometheus, Grafana, k6. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [metrics](../../docs/observability/metrics.md)
- [logging](../../docs/observability/logging.md)
- [monitoring-dashboard](../../docs/observability/monitoring-dashboard.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  L["k6 load"] --> G["gateway-service"]
  G --> O["order-service"]
  G --> P["payment-service"]
  PR["Prometheus"] -->|"scrape /actuator/prometheus"| G & O & P
  PR --> AL["Alert rules"]
  GF["Grafana"] --> PR
  G -->|"JSON logs"| ST["stdout"]
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant P as Prometheus
  participant F as Grafana
  C->>G: Request
  G->>G: Update timer by route and status
  G->>G: Write JSON access log
  G-->>C: Response
  P->>G: Scrape every 15 s
  P->>P: Evaluate alert rules
  F->>P: PromQL query
  P-->>F: Time series
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Signal design, labels and alert decisions | - |
| `gateway-service/` | Gateway with metrics, structured logs and management port | 8080 |
| `services/` | Order and payment services with adjustable faults | - |
| `dashboards/` | Provisioned Grafana dashboards: overview, route, resource | - |
| `tests/` | Load profile, metric assertions and alert tests | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```json
{"@timestamp":"2026-12-24T10:42:07.120Z","log":{"level":"INFO","logger":"access"},"message":"request completed","correlation":{"id":"demo-12345678"},"route":{"id":"payments"},"http":{"request":{"method":"POST"},"response":{"status_code":503}},"event":{"duration_ms":12}}
```

```text
spring_cloud_gateway_requests_seconds_count{httpMethod="POST",httpStatusCode="503",outcome="SERVER_ERROR",routeId="payments"} 17
```

## 3. Implementation plan

### Folder structure

```text
10-observability/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── services/
├── dashboards/
└── tests/

Structure of each Java service:
<service>/
├── pom.xml
├── mvnw, mvnw.cmd, .mvn/
├── Dockerfile
└── src/
    ├── main/java/com/example/gateway/<service>/
    ├── main/resources/application.yml
    └── test/java/com/example/gateway/<service>/
```

### Configuration files

| File | Purpose |
|---|---|
| `gateway-service/.../application.yml` | Metrics, histogram buckets, log format, management port |
| `prometheus.yml` | Scrape targets |
| `../../docker/monitoring/alerts.yml` | Alert rules |
| `../../docker/monitoring/grafana/` | Data-source provisioning |
| `dashboards/*.json` | Dashboards |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `prometheus` | `prom/prometheus:v3.17.0` | default | 9090 |
| `grafana` | `grafana/grafana:13.4.1` | default | 3000 |
| `gateway-service` | Built from source | `app` | 8080 |
| `order-service` | Built from source | `app` | none |
| `payment-service` | Built from source | `app` | none |

### REST endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/orders/{id}` | Normal traffic |
| POST | `/api/v1/payments` | Traffic with injected faults |
| GET | `:9000/actuator/prometheus` | Scraping, internal network only |
| GET | `:9000/actuator/health/readiness` | Health check |

### Security requirements

- Keep the management port unpublished.
- Change Grafana's initial password and disable anonymous access.
- Mask authorisation headers, keys and card data in logs. Test this automatically.

### Error handling requirements

- Missing metrics (`absent()`) raise their own alert.
- Record gateway-generated errors separately from upstream errors.

## 4. Practical exercises

1. **Structured logs.** Output JSON and prove that the correlation ID survives a thread change.
2. **Gateway metrics.** Enable the request timer and inspect its labels.
3. **Histogram.** Publish buckets and calculate p95 per route.
4. **Dashboards.** Build the three levels and provision them from files.
5. **Alerts.** Alert on error ratio and latency; trigger both with injected faults.
6. **Cardinality.** Add the raw path as a label on a branch, count the series, then revert.
7. **Incident exercise.** Let a colleague inject a fault, and find it using only the dashboards.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i http://localhost:8080/api/v1/orders/1001
curl -sG http://localhost:9090/api/v1/query --data-urlencode 'query=sum(rate(spring_cloud_gateway_requests_seconds_count{outcome="SERVER_ERROR"}[5m])) / sum(rate(spring_cloud_gateway_requests_seconds_count[5m]))'
curl -s http://localhost:9090/api/v1/targets
docker compose logs gateway-service --no-log-prefix | jq -R 'fromjson? | select(.http.response.status_code >= 500)'
```

PowerShell:

```powershell
(Invoke-RestMethod http://localhost:9090/api/v1/targets).data.activeTargets | Select-Object scrapeUrl, health
docker compose logs gateway-service --no-log-prefix | Where-Object { $_.StartsWith('{') } | ConvertFrom-Json | Where-Object { $_.http.response.status_code -ge 500 }
```

### Postman scenarios

- Runner mixes successful, 4xx and 5xx requests to fill the dashboards.
- Query the Prometheus API and assert that the error ratio rises.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | All targets | `up == 1` |
| P2 | Positive | 100 requests on one route | Counter increases by 100 |
| P3 | Positive | Correlation ID | Present in gateway and service log |
| N1 | Negative | `/actuator/prometheus` through the public port | 404 |
| N2 | Negative | Request with a token | Token absent from logs |
| N3 | Negative | 1,000 different IDs in paths | Series count stays constant |
| F1 | Failure | 20% payment errors | Alert fires within five minutes |
| F2 | Failure | Prometheus stopped | Requests unaffected |
| F3 | Failure | Service stopped | Target `down`, 503 visible per route |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/10-observability
docker compose --profile app up -d --build
```

### Health checks

```bash
docker compose ps
docker compose --profile app ps
```

### URLs

| Purpose | URL |
|---|---|
| Gateway | http://localhost:8080 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 |

### Run the tests

Bash:

```bash
# in each Java service folder
./mvnw verify
```

PowerShell:

```powershell
# in each Java service folder
.\mvnw.cmd verify
```

Tests against the running stack, in the lab folder. Scripts (`*.sh`) need Bash, on Windows Git Bash or WSL, and partly `jq`:

```bash
# targets, metrics and logs; takes about a minute
./tests/smoke.sh
# traffic for the dashboards
docker compose run --rm k6
# 20% errors; "0 0" switches back
./tests/fault.sh payment-service 0.2 0
# alert rules
docker compose run --rm --no-deps --entrypoint promtool prometheus test rules ../tests/alerts.test.yml
```

### Stop and clean up

```bash
docker compose --profile app down
# also deletes the data volumes of this lab
docker compose --profile app down -v
```

## 7. Architecture review

| Topic | Consideration |
|---|---|
| Design trade-offs | More labels bring more insight and more cost |
| Production | Alertmanager, long-term storage, log aggregation |
| Scalability | Recording rules for expensive queries |
| Security | Metrics reveal internal structure; protect access |
| Observability | Add SLOs with burn-rate alerts |
| Improvements | Exemplars linked to traces from Lab 11 |

## 8. Completion checklist

- [ ] Structured JSON logs
- [ ] Correlation ID across threads and services
- [ ] Gateway request metrics with histogram
- [ ] Private management port
- [ ] Prometheus scraping and alert rules
- [ ] Three provisioned dashboards
- [ ] Error-rate and latency alerts proven
- [ ] Log masking tested
- [ ] Cardinality tested
- [ ] Automated tests for P1–P3, N1–N3, F1–F3

---

[Repository index](../../README.md) · [Previous lab](../09-canary-and-blue-green/README.md) · [Next lab](../11-distributed-tracing/README.md)
