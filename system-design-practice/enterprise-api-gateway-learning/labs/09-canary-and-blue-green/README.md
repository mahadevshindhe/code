# Lab 09 – Canary and Blue-Green

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Release a new version by percentage and by switch, decide on measured health, and roll back quickly.

### Business scenario

A Meridian Pay release doubled latency for one merchant and took 40 minutes to revert. Future releases must limit exposure to 5% at first and roll back within one minute.

### Learning outcomes

- Split traffic by weight and by header
- Define a promotion rule in numbers
- Automate gradual rollout and rollback
- Perform a blue-green switch including draining

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 9090, 8080
- Lab 01; metrics from Lab 10 are helpful

### Technologies

Spring Cloud Gateway `Weight` predicate, Prometheus, WireMock, k6. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [canary-deployment](../../docs/traffic-management/canary-deployment.md)
- [blue-green-deployment](../../docs/traffic-management/blue-green-deployment.md)
- [traffic-splitting](../../docs/traffic-management/traffic-splitting.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  L["k6 load"] --> G["gateway-service"]
  G -->|"95%"| B["pricing stable / blue"]
  G -->|"5%"| N["pricing canary / green"]
  G -->|"metrics by route"| P["Prometheus"]
  S["rollout script"] -->|"1 query health"| P
  S -->|"2 change weights"| G
```

### Request flow

```mermaid
sequenceDiagram
  participant S as Rollout script
  participant G as Gateway
  participant P as Prometheus
  S->>G: Set canary weight to 5
  loop each step: 5, 25, 50, 100
    S->>S: Wait for the observation period
    S->>P: Error ratio and p95 by route
    alt Within thresholds
      S->>G: Increase weight
    else Threshold violated
      S->>G: Set canary weight to 0
      S->>S: Stop and report
    end
  end
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Rollout design and decisions | - |
| `gateway-service/` | Weighted routes, header override, protected weight update | 8080 |
| `services/` | WireMock mappings for stable and canary with adjustable faults | - |
| `rollout/` | Rollout script and threshold configuration | - |
| `tests/` | Distribution, promotion and rollback tests | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api/v1/prices/sku-1 HTTP/1.1
X-Canary: always

HTTP/1.1 200 OK
X-Served-By: pricing-canary

{"sku":"sku-1","amount":"9.99","currency":"GBP"}
```

## 3. Implementation plan

### Folder structure

```text
09-canary-and-blue-green/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── services/
├── rollout/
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
| `gateway-service/.../CanaryRoutes.java` | Weighted routes; built in code, because the weight changes at run time |
| `rollout/thresholds.toml` | Steps, observation time, limits |
| `rollout/prometheus.yml` | Scraping every 5 seconds, so that a rollback within a minute is possible |

| Rule | Value |
|---|---|
| Steps | 5, 25, 50, 100% |
| Observation | 2 minutes in the lab, longer in production |
| Minimum canary requests per step | 200 |
| 5xx difference to stable | At most 0.5 percentage points |
| p95 ratio to stable | At most 1.2 |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `pricing-stable` | `wiremock/wiremock:3.13.3` | default | none |
| `pricing-canary` | `wiremock/wiremock:3.13.3` | default | none |
| `prometheus` | `prom/prometheus:v3.17.0` | default | 9090 |
| `gateway-service` | Built from source | `app` | 8080 |

### REST endpoints

| Method | Path | Behaviour |
|---|---|---|
| GET | `/api/v1/prices/{sku}` | Weighted |
| GET | `/api/v1/prices/{sku}` with `X-Canary: always` | Always canary |
| GET | `/api/v1/prices/{sku}` with `X-Canary: never` | Always stable |

### Security requirements

- Restrict the header override to testers, or strip it at the public edge.
- Changing weights is a production change: authenticate, authorise and audit it.
- Keep the gateway's actuator on the management port.

### Error handling requirements

- Missing metrics count as a failed check, never as success.
- Too few requests: extend the observation, do not promote.
- Canary failures are visible to clients. Decide whether idempotent calls may be retried on stable, and exclude those retries from the canary metric.

## 4. Practical exercises

1. **Weights.** Configure 95/5 and measure the distribution over 1,000 requests.
2. **Header override.** Force canary and stable, and check route order.
3. **Manual rollout.** Go through all steps and evaluate the queries yourself.
4. **Automatic rollback.** Inject 10% errors in the canary; the script must revert within one minute.
5. **Latency regression.** Inject 300 ms and verify that the p95 rule triggers.
6. **Blue-green.** Smoke-test green by header, switch 0 to 100, drain blue, and switch back.
7. **Sticky assignment.** Assign by a hash of the customer ID and compare the user experience.

## 5. Testing

### cURL commands

Bash:

```bash
for i in $(seq 1 1000); do curl -s -D - -o /dev/null http://localhost:8080/api/v1/prices/sku-1 | grep -i x-served-by; done | sort | uniq -c
curl -i -H "X-Canary: always" http://localhost:8080/api/v1/prices/sku-1
curl -sG http://localhost:9090/api/v1/query --data-urlencode 'query=sum by (routeId)(rate(spring_cloud_gateway_requests_seconds_count[1m]))'
```

PowerShell:

```powershell
1..200 | ForEach-Object { (Invoke-WebRequest http://localhost:8080/api/v1/prices/sku-1).Headers['X-Served-By'] } | Group-Object
```

### Postman scenarios

- Runner with 200 iterations counting `X-Served-By` in a collection variable.
- Separate folder for header overrides.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | 95/5 over 1,000 requests | Canary share between 3% and 7% |
| P2 | Positive | Healthy canary | Script promotes to 100% |
| P3 | Positive | Blue-green switch under load | No failed requests |
| N1 | Negative | Unauthorised weight change | 401 or 403 |
| N2 | Negative | Prometheus unavailable | No promotion |
| F1 | Failure | 10% canary errors | Rollback within one minute |
| F2 | Failure | Canary 300 ms slower | Rollback on p95 |
| F3 | Failure | Canary container stopped | Rollback; stable unaffected |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/09-canary-and-blue-green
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
# routing, weights and access rules
./tests/smoke.sh
# decision rules of the rollout script
(cd rollout && python -m unittest)
# traffic; keep it running in a second terminal
docker compose run --rm k6
# automatic rollout through all steps
docker compose run --rm rollout
# one manual step or a blue-green switch
docker compose run --rm rollout set 100
# exercise 4; also: slow, none
./tests/canary-fault.sh errors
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
| Design trade-offs | Canary limits exposure and takes time; blue-green is simple and all-or-nothing |
| Production | Use a delivery tool such as Argo Rollouts or Flagger on Kubernetes |
| Scalability | The canary must be sized for its share |
| Security | Weight changes are privileged |
| Observability | Metrics per version are a prerequisite |
| Improvements | Business metrics, statistical comparison, sticky assignment |

## 8. Completion checklist

- [ ] Stable and canary versions identifiable in responses
- [ ] Weighted routing
- [ ] Header override
- [ ] Metrics by version
- [ ] Numeric promotion thresholds
- [ ] Automated gradual rollout
- [ ] Automated rollback under one minute
- [ ] Blue-green switch without failed requests
- [ ] Protected weight changes
- [ ] Automated tests for P1–P3, N1–N2, F1–F3

---

[Repository index](../../README.md) · [Previous lab](../08-api-versioning/README.md) · [Next lab](../10-observability/README.md)
