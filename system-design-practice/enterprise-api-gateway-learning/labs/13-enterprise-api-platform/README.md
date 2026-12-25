# Lab 13 – Enterprise API Platform

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Combine the previous labs into one FinTech reference platform that is secure, resilient, observable and versioned, then defend its design in a review.

### Business scenario

Meridian Pay launches a payment platform for its app and for merchants. Customers place orders and pay; merchants read settlements. Requirements: no duplicate charges, 99.95% availability, p95 under 300 ms, complete audit trail, and API v1 supported for 12 months after v2 launches.

### Learning outcomes

- Integrate identity, limits, resilience and telemetry without conflicting policies
- Implement idempotent payment creation
- Validate the platform through failure scenarios
- Present and justify architecture decisions

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8180, 9090, 3000, 16686, 8080
- Labs 01 to 04, 08, and 10 to 12
- At least 8 GB of memory for Docker

### Technologies

Spring Boot, Spring Cloud Gateway, Keycloak, Redis, PostgreSQL, Flyway, Resilience4j, Prometheus, Grafana, OpenTelemetry, Jaeger, Testcontainers, k6. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [enterprise-api-gateway-architecture](../../docs/architecture/enterprise-api-gateway-architecture.md)
- [fintech-api-platform](../../reference-architectures/fintech-api-platform/README.md)
- [solution-architect-checklist](../../interview-preparation/solution-architect-checklist.md)

## 2. Architecture

### Components

```mermaid
flowchart TB
  A["App"] --> G
  M["Merchant"] --> G
  G["gateway-service<br/>JWT, quotas, versions, breakers"]
  G --> CS["customer-service"]
  G --> O1["order-service"]
  G --> PS["payment-service"]
  PS -->|"check order and amount"| O1
  PS --> EX["Payment provider stub"]
  CS & O1 & PS --> DB[("PostgreSQL<br/>one database per service")]
  G -.-> K["Keycloak"]
  G -.-> R[("Redis")]
  G & CS & O1 & PS -.-> OT["Collector, Jaeger"]
  PR["Prometheus, Grafana"] -.-> G & CS & O1 & PS
```

### Request flow

```mermaid
sequenceDiagram
  participant C as App
  participant G as Gateway
  participant R as Redis
  participant P as Payment service
  participant D as PostgreSQL
  participant X as Provider
  C->>G: POST /api/v2/payments, token, Idempotency-Key
  G->>G: Validate token and role
  G->>R: Check quota
  G->>P: Forward with traceparent
  P->>P: Check order and amount at the order service
  P->>D: Insert key and PENDING payment
  alt Key already exists
    P-->>C: Stored result
  else New key
    P->>X: Charge with provider reference
    X-->>P: Accepted
    P->>D: Update to CAPTURED
    P-->>C: 201
  end
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Complete architecture, decisions and failure analysis | - |
| `gateway-service/` | All gateway policy from Labs 01 to 12 | 8080 |
| `customer-service/` | Customer profile with ownership checks | 8081 |
| `order-service/` | Orders in v1 and v2 through an adapter | 8082 |
| `payment-service/` | Idempotent payments, provider integration, reconciliation | 8083 |
| `provider-stub/` | WireMock mappings for the external payment provider | - |
| `platform/` | Lab-specific settings for identity, data and monitoring | - |
| `tests/` | End-to-end, failure and load tests | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
POST /api/v2/payments HTTP/1.1
Authorization: Bearer <token>
Idempotency-Key: 5b7f2a90-1f0e-4a6c-9a9e-2f6a1c0d7e55
Content-Type: application/json

{"orderId":"1001","amount":{"value":"42.50","currency":"GBP"}}

HTTP/1.1 201 Created
Location: /api/v2/payments/p-77

{"id":"p-77","status":"CAPTURED"}
```

If the provider does not answer in time, the response is `202 Accepted` with status `PENDING`. A reconciliation job determines the final result after 30 to 40 seconds.

The provider stub reacts to the amount. The lab contains matching orders of `alice`: `1010` (13.00, declined), `1011` (20.00, timeout) and `1012` (50.00, provider error).

The idempotency key protects against repeated requests. It does not prevent two deliberate payments for one order with different keys; a real platform needs a rule for that.

## 3. Implementation plan

### Folder structure

```text
13-enterprise-api-platform/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── customer-service/
├── order-service/
├── payment-service/
├── provider-stub/
├── platform/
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
| `gateway-service/.../application.yml` | Routes, security, quotas, resilience |
| `*-service/src/main/resources/db/migration/` | Flyway migrations |
| `platform/keycloak/` | Realm based on Lab 02 with the roles `customer` and `merchant` |
| `platform/postgres/init.sh` | One database and one user per service |
| `provider-stub/mappings/` | Success, decline, delay, error |
| `../../docker/monitoring/` | Prometheus, alerts, collector |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `keycloak-db` | `postgres:18.7-alpine` | default | none |
| `postgres` | `postgres:18.7-alpine` | default | none |
| `keycloak` | `quay.io/keycloak/keycloak:26.8.4` | default | 8180 |
| `redis` | `redis:8.12.2-alpine` | default | none |
| `payment-provider` | `wiremock/wiremock:3.13.3` | default | none |
| `prometheus` | `prom/prometheus:v3.17.0` | default | 9090 |
| `grafana` | `grafana/grafana:13.4.1` | default | 3000 |
| `jaeger` | `jaegertracing/jaeger:2.23.0` | default | 16686 |
| `otel-collector` | `otel/opentelemetry-collector-contrib:0.167.0` | default | none |
| `gateway-service` | Built from source | `app` | 8080 |
| `customer-service` | Built from source | `app` | none |
| `order-service` | Built from source | `app` | none |
| `payment-service` | Built from source | `app` | none |

### REST endpoints

| Method | Path | Role | Quota | Resilience |
|---|---|---|---|---|
| GET | `/api/v1/orders/{id}` | customer | 10/s | Retry, breaker; deprecated |
| GET | `/api/v2/orders/{id}` | customer | 10/s | Retry, breaker |
| POST | `/api/v2/orders` | customer | 5/s | Breaker |
| POST | `/api/v2/payments` | customer | 2/s | Breaker, no gateway retry |
| GET | `/api/v2/payments/{id}` | customer, owner | 10/s | Retry, breaker |
| GET | `/api/v2/settlements` | merchant | 1/s | Bulkhead |
| GET | `/api/v2/customers/me` | customer | 10/s | Retry, breaker |

### Security requirements

- Token validation at gateway and service; ownership checks in services.
- One database and one database user per service.
- No card data: the platform stores only its own payment ID, which is also the reference at the provider.
- Append-only audit entries for payment state changes.
- All secrets from the environment.

### Error handling requirements

- One problem-details format for all services, always with the correlation ID.
- 409 for an idempotency key currently in progress, 422 when a key is reused with different content.
- 202 for an unknown provider result; never claim failure when the outcome is unknown.
- 429 for quotas, 503 with `Retry-After` for open breakers.

## 4. Practical exercises

1. **Integration.** Assemble the services from the previous labs and define the filter order.
2. **Idempotency.** Send 50 identical payments concurrently and prove exactly one charge.
3. **Unknown result.** Let the provider process a payment without answering; reconcile it.
4. **Policy conflicts.** Check that retry, timeout, breaker and limit values fit each other, using a calculated budget.
5. **Failure drill.** Stop Redis, Keycloak, the provider, and one service in turn. Compare with your prediction.
6. **Load.** Reach p95 under 300 ms at a rate you justify, and identify the first bottleneck.
7. **Design review.** Write an ADR for a decision you would change in production and present the platform in 15 minutes.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v2/customers/me
curl -i -X POST http://localhost:8080/api/v2/payments -H "Authorization: Bearer $TOKEN" -H "Idempotency-Key: demo-key-1" -H "Content-Type: application/json" -d '{"orderId":"1001","amount":{"value":"42.50","currency":"GBP"}}'
curl -i -X POST http://localhost:8080/api/v2/payments -H "Authorization: Bearer $TOKEN" -H "Idempotency-Key: demo-key-1" -H "Content-Type: application/json" -d '{"orderId":"1001","amount":{"value":"99.00","currency":"GBP"}}'
```

PowerShell:

```powershell
$h = @{ Authorization = "Bearer $token"; 'Idempotency-Key' = 'demo-key-1' }
$b = @{ orderId = '1001'; amount = @{ value = '42.50'; currency = 'GBP' } } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v2/payments -Headers $h -ContentType 'application/json' -Body $b
```

### Postman scenarios

- Complete journey: log in, create order, pay, repeat payment, read settlement as merchant.
- Failure folder that switches the provider stub.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Order and payment journey | 201 for both |
| P2 | Positive | Repeated payment with the same key | Same result, one charge |
| P3 | Positive | v1 order | 200 with deprecation headers |
| N1 | Negative | Another customer's payment | 404 |
| N2 | Negative | Customer reads settlements | 403 |
| N3 | Negative | Same key, different amount | 422 |
| N4 | Negative | Quota exceeded | 429 |
| F1 | Failure | Provider times out | 202, later reconciled |
| F2 | Failure | Redis stopped | Platform continues, alert |
| F3 | Failure | Keycloak stopped | Existing tokens work |
| F4 | Failure | Customer service stopped | Payments continue |
| F5 | Load | Agreed rate for 10 minutes | p95 under 300 ms, errors under 0.05% |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/13-enterprise-api-platform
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
| Keycloak | http://localhost:8180 |
| Grafana | http://localhost:3000 |
| Prometheus | http://localhost:9090 |
| Jaeger | http://localhost:16686 |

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
# complete journey and failures; takes about two minutes
./tests/smoke.sh --with-failures
# load test, 10 minutes
docker compose run --rm k6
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
| Design trade-offs | Consistency and simplicity over maximum decoupling |
| Production | Separate gateways for app and merchants, managed data services, secret store |
| Scalability | Payment database and provider limits constrain before the gateway |
| Security | Threat model, DPoP or mTLS for merchants, penetration test, PCI DSS scope |
| Observability | SLO dashboard with business metrics such as payment acceptance |
| Improvements | Events with an outbox, Kubernetes, multi-region concept |

## 8. Completion checklist

- [ ] Three business services with their own databases
- [ ] Gateway with integrated policy
- [ ] Keycloak realm with customer, merchant and admin
- [ ] Quotas per role and route
- [ ] Breakers, timeouts and bulkhead with a calculated budget
- [ ] Idempotent payments
- [ ] Reconciliation for unknown results
- [ ] v1 and v2 with deprecation headers
- [ ] Metrics, dashboards, alerts and traces
- [ ] Audit entries for payments
- [ ] Failure drill documented
- [ ] Load objective proven
- [ ] Architecture review presented
- [ ] Automated tests for P1–P3, N1–N4, F1–F5

---

[Repository index](../../README.md) · [Previous lab](../12-gateway-high-availability/README.md)
