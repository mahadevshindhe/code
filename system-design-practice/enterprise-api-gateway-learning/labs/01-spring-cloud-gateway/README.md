# Lab 01 – Spring Cloud Gateway

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Build a Spring Cloud Gateway in front of three Spring Boot services, with explicit routes, header policy, correlation IDs and one consistent error format. Every later lab extends this baseline.

### Business scenario

Meridian Pay, a fictional payments company, exposes customer, order and payment capabilities to a mobile app. Each service currently has its own public URL, error format and logging. The company wants one entry point, so that services can be reorganised without a mobile release.

### Learning outcomes

- Configure routes with path and method predicates and explain which route wins
- Choose between `WebFilter` and `GlobalFilter`, and set the order deliberately
- Return RFC 9457 problem details for gateway-generated errors
- Explain why blocking code in a gateway filter is harmful

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8080
- Spring Boot and basic knowledge of reactive programming

### Technologies

Java 21, Spring Boot, Spring Cloud Gateway (WebFlux), Maven, Docker Compose, JUnit, WireMock. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [microservices-routing](../../docs/architecture/microservices-routing.md)
- [api-gateway-introduction](../../docs/fundamentals/api-gateway-introduction.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] -->|":8080"| G["gateway-service"]
  subgraph net["backend network, not published"]
    G -->|"/api/v1/customers"| CS["customer-service :8081"]
    G -->|"/api/v1/orders"| OS["order-service :8082"]
    G -->|"/api/v1/payments"| PS["payment-service :8083"]
  end
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant O as Order service
  C->>G: GET /api/v1/orders/1001
  G->>G: Create or validate X-Correlation-Id
  G->>G: Match route orders, rewrite path
  G->>O: GET /orders/1001 + X-Correlation-Id
  O-->>G: 200 JSON
  G->>G: Add response headers, remove Server
  G-->>C: 200 + X-Correlation-Id
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `gateway-service/` | Spring Cloud Gateway application: routes, correlation filter, header policy, error handling | 8080 |
| `customer-service/` | Spring MVC service with in-memory customers | 8081 |
| `order-service/` | Spring MVC service with in-memory orders | 8082 |
| `payment-service/` | Spring MVC service with in-memory payments | 8083 |
| `tests/` | Cross-service tests that run against the Compose stack | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api/v1/orders/1001 HTTP/1.1
Host: localhost:8080
X-Correlation-Id: 7f0c2a52-6a5e-4f0e-9f58-1d2b8a7c9e11

HTTP/1.1 200 OK
Content-Type: application/json
X-Correlation-Id: 7f0c2a52-6a5e-4f0e-9f58-1d2b8a7c9e11

{"id":"1001","customerId":"c-1","status":"CONFIRMED","total":{"amount":"42.50","currency":"GBP"}}
```

```http
HTTP/1.1 503 Service Unavailable
Content-Type: application/problem+json

{"type":"about:blank","title":"Service Unavailable","status":503,"detail":"The orders service is unavailable.","instance":"/api/v1/orders/1001","correlationId":"7f0c2a52-6a5e-4f0e-9f58-1d2b8a7c9e11"}
```

## 3. Implementation plan

### Folder structure

```text
01-spring-cloud-gateway/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── customer-service/
├── order-service/
├── payment-service/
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
| `gateway-service/src/main/resources/application.yml` | Routes, timeouts, actuator exposure |
| `*/src/main/resources/application.yml` | Service name and port |
| `*/Dockerfile` | Multi-stage build on Java 21, non-root user |
| `docker-compose.yml` | Network and health checks |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `gateway-service` | Built from source | `app` | 8080 |
| `customer-service` | Built from source | `app` | none |
| `order-service` | Built from source | `app` | none |
| `payment-service` | Built from source | `app` | none |

### REST endpoints

| Method | Gateway path | Service path | Result |
|---|---|---|---|
| GET | `/api/v1/customers/{id}` | `/customers/{id}` | 200, 404 |
| GET | `/api/v1/orders/{id}` | `/orders/{id}` | 200, 404 |
| POST | `/api/v1/orders` | `/orders` | 201 with `Location`, 400 |
| GET | `/api/v1/payments/{id}` | `/payments/{id}` | 200, 404 |
| POST | `/api/v1/payments` | `/payments` | 201, 400 |
| GET | `/actuator/health` | Gateway only | 200, 503 |

### Security requirements

- Only the gateway publishes a host port.
- Strip inbound `X-User-*` and `X-Internal-*` headers.
- Expose only `health` and `info` through actuator.
- Accept a client correlation ID only if it matches `^[A-Za-z0-9-]{8,64}$`; otherwise generate one.

### Error handling requirements

- Unmatched route: 404 problem details.
- Connection refused or DNS failure: 503. Response timeout: 504.
- Service 4xx and 5xx responses pass through unchanged.
- Never return stack traces, hostnames or exception class names.

## 4. Practical exercises

1. **Routes in YAML.** Define the three routes and verify each with cURL.
2. **Route precedence.** Add an overlapping `/api/v1/orders/export/**` route, observe the wrong match, then fix it with `order`.
3. **Correlation filter.** Implement a `WebFilter` that validates or creates the ID, forwards it and returns it, including on errors. Compare it with a `GlobalFilter`, which does not run when no route matches.
4. **Global error handling.** Map connection failure, timeout and no-route to problem details.
5. **Header policy.** Remove `Server` and `X-Powered-By`, and add security headers with a default filter.
6. **Blocking experiment.** Add `Thread.sleep(500)` to a filter on a branch, run 200 concurrent requests, record the latency of *all* routes, then revert.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i http://localhost:8080/api/v1/customers/c-1
curl -i -H "X-Correlation-Id: demo-12345678" http://localhost:8080/api/v1/orders/1001
curl -i -X POST http://localhost:8080/api/v1/orders -H "Content-Type: application/json" -d '{"customerId":"c-1","amount":"42.50","currency":"GBP"}'
curl -i http://localhost:8080/api/v1/unknown
```

PowerShell:

```powershell
$body = @{ customerId = 'c-1'; amount = '42.50'; currency = 'GBP' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/orders -ContentType 'application/json' -Body $body
```

### Postman scenarios

- Collection variable `baseUrl`; folder per service.
- Collection-level test: every response carries `X-Correlation-Id`.
- Chain: create order, save the ID from `Location`, read it back.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Read an existing customer, order and payment | 200 |
| P2 | Positive | Create an order | 201 with `Location` |
| P3 | Positive | Supplied valid correlation ID | Same ID returned and logged by the service |
| N1 | Negative | Unknown path | 404 problem details |
| N2 | Negative | Invalid order body | 400 from the service |
| N3 | Negative | Correlation ID containing spaces or over 64 characters | New ID generated |
| N4 | Negative | Client sends `X-User-Id` | Header absent at the service |
| F1 | Failure | `docker compose stop order-service` | 503 for orders, 200 for customers |
| F2 | Failure | Order service delays beyond the response timeout | 504 |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/01-spring-cloud-gateway
docker compose --profile app up -d --build
```

### Health checks

```bash
docker compose ps
curl http://localhost:8080/actuator/health
```

In PowerShell, use `curl.exe http://localhost:8080/actuator/health`.

### URLs

| Purpose | URL |
|---|---|
| Gateway | http://localhost:8080 |
| Gateway health | http://localhost:8080/actuator/health |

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
# all cases except failures
./tests/smoke.sh
# also stops the order service
./tests/smoke.sh --with-failures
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
| Design trade-offs | YAML routes are reviewable and simple; Java DSL is type-safe but needs a rebuild |
| Production | Externalise routes, set connect and response timeouts, enable graceful shutdown |
| Scalability | The gateway is stateless; add instances behind a load balancer |
| Security | No authentication yet; do not expose this lab publicly |
| Observability | Correlation ID in logs; metrics and traces follow in Labs 10 and 11 |
| Improvements | OpenAPI contracts, contract tests, route policy checks in CI |

## 8. Completion checklist

- [ ] Three services with health endpoints
- [ ] Gateway routes for customers, orders and payments
- [ ] Path rewriting from external to internal paths
- [ ] Correlation ID filter with input validation
- [ ] Request and response header policy
- [ ] Problem-details error handling for 404, 503 and 504
- [ ] Connect and response timeouts
- [ ] Dockerfiles with a non-root user
- [ ] Compose health checks and private backend network
- [ ] Automated tests for P1–P3, N1–N4, F1–F2

---

[Repository index](../../README.md) · [Next lab](../02-keycloak-jwt-security/README.md)
