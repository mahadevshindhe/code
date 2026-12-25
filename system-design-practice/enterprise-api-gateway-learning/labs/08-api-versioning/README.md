# Lab 08 – API Versioning

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Run v1 and v2 of an API side by side, route by URI and by header, and retire v1 with standard deprecation signals.

### Business scenario

Orders currently return `customerName` as one string. Partners need structured names and line items. Twelve partners still depend on v1 and will migrate at different speeds.

### Learning outcomes

- Distinguish compatible from breaking change
- Implement URI and header versioning at the gateway
- Publish `Deprecation` and `Sunset` headers
- Measure version usage per consumer and plan retirement

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8080
- Lab 01

### Technologies

Spring Cloud Gateway, Spring Boot, OpenAPI, WireMock, JUnit. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [api-versioning](../../docs/traffic-management/api-versioning.md)
- [api-governance](../../docs/architecture/api-governance.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  P["Partner on v1"] -->|"/api/v1/orders"| G["gateway-service"]
  N["New client"] -->|"/api/v2/orders"| G
  H["Header client"] -->|"/api/orders + X-API-Version"| G
  G -->|"+ Deprecation, Sunset"| V1["order-service-v1"]
  G --> V2["order-service-v2"]
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant V1 as Orders v1
  participant V2 as Orders v2
  C->>G: GET /api/orders/1001, X-API-Version 1
  G->>V1: GET /orders/1001
  V1-->>G: 200 old model
  G-->>C: 200 + Deprecation + Sunset + Vary
  C->>G: GET /api/orders/1001, X-API-Version 2
  G->>V2: GET /orders/1001
  V2-->>C: 200 new model
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Version lifecycle and decisions | - |
| `gateway-service/` | Version routes, header policy, usage metric | 8080 |
| `order-service-v1/` | Old contract, maintenance only | 8081 |
| `order-service-v2/` | Current contract | 8082 |
| `contracts/` | OpenAPI documents for v1 and v2 | - |
| `tests/` | Contract and routing tests | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api/v1/orders/1001 HTTP/1.1

HTTP/1.1 200 OK
Deprecation: @1798761600
Sunset: Fri, 31 Dec 2027 23:59:59 GMT
Link: <https://developer.example.com/migrate-v2>; rel="deprecation"

{"id":"1001","customerName":"Asha Rao","total":"42.50"}
```

```http
GET /api/v2/orders/1001 HTTP/1.1

HTTP/1.1 200 OK

{"id":"1001","customer":{"givenName":"Asha","familyName":"Rao"},"total":{"amount":"42.50","currency":"GBP"},"lines":[]}
```

## 3. Implementation plan

### Folder structure

```text
08-api-versioning/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── order-service-v1/
├── order-service-v2/
├── contracts/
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
| `contracts/orders-v1.yaml`, `contracts/orders-v2.yaml` | Source of truth for each version |
| `gateway-service/.../application.yml` | Version routes and deprecation headers |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `gateway-service` | Built from source | `app` | 8080 |
| `order-service-v1` | Built from source | `app` | none |
| `order-service-v2` | Built from source | `app` | none |

### REST endpoints

| Method | Path | Version selection |
|---|---|---|
| GET | `/api/v1/orders/{id}` | URI, v1 |
| GET | `/api/v2/orders/{id}` | URI, v2 |
| GET | `/api/orders/{id}` | Header `X-API-Version: 1` or `2` |
| GET | `/api/orders/{id}` without header | Documented default: v1 until sunset |

### Security requirements

- Apply identical authentication and limits to both versions; old versions are a common weak point.
- Patch v1 for vulnerabilities until its last day.

### Error handling requirements

- Unsupported version: 400 problem details listing supported versions.
- Retired version: 410 Gone with a migration link.
- Conflicting URI and header: the URI wins; document it.

## 4. Practical exercises

1. **Classify changes.** Decide for ten proposed changes whether each is breaking, and justify it.
2. **URI versioning.** Route `/api/v1` and `/api/v2` to separate services.
3. **Header versioning.** Add header routes and `Vary: X-API-Version`.
4. **Deprecation.** Add headers to v1 and a counter by version and consumer.
5. **Adapter.** Replace the v1 service with an adapter in v2 and prove with contract tests that v1 clients notice nothing.
6. **Brown-out and retirement.** Return 410 for v1 during a planned interval, then permanently.
7. **Framework comparison.** Evaluate Spring Cloud Gateway's `Version` predicate and Spring Framework 7 API versioning against the manual header route.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i http://localhost:8080/api/v1/orders/1001
curl -i http://localhost:8080/api/v2/orders/1001
curl -i -H "X-API-Version: 2" http://localhost:8080/api/orders/1001
curl -i -H "X-API-Version: 9" http://localhost:8080/api/orders/1001
```

PowerShell:

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/orders/1001 -Headers @{ 'X-API-Version' = '2' }
(Invoke-WebRequest -Uri http://localhost:8080/api/v1/orders/1001).Headers['Sunset']
```

### Postman scenarios

- Import both OpenAPI files as separate collections.
- Validate each response against its schema.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | v1 by URI | 200, old model, deprecation headers |
| P2 | Positive | v2 by URI | 200, new model, no deprecation headers |
| P3 | Positive | Header selects v2 | 200, new model, `Vary` present |
| P4 | Positive | No header | 200, documented default |
| N1 | Negative | Version 9 | 400 with supported versions |
| N2 | Negative | v2 body sent to v1 | 400 |
| N3 | Negative | v1 after retirement | 410 |
| F1 | Failure | v2 stopped | v1 unaffected, v2 returns 503 |
| F2 | Failure | Breaking edit to the v1 contract | CI comparison fails |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/08-api-versioning
docker compose --profile app up -d --build
```

### Health checks

```bash
docker compose ps
curl http://localhost:8080/readyz
```

In PowerShell, use `curl.exe http://localhost:8080/readyz`.

### URLs

| Purpose | URL |
|---|---|
| Gateway | http://localhost:8080 |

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
# all version cases
./tests/smoke.sh
# compares the v1 contract with the committed one
./tests/contract-diff.sh
# exercise 6
V1_RETIRED_AT=2020-01-01T00:00:00Z docker compose --profile app up -d && ./tests/smoke.sh --retired
# exercise 5: v1 through the adapter
docker compose -f docker-compose.yml -f compose.adapter.yml --profile app up -d --build && ./tests/smoke.sh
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
| Design trade-offs | URI is visible and simple; header keeps URIs stable but complicates support |
| Production | At most two live majors, automated breaking-change detection |
| Scalability | Scale versions independently according to usage |
| Security | Uniform policy for all versions |
| Observability | Requests by version and consumer; alert when a retired version is called |
| Improvements | Consumer-driven contracts, generated changelog |

## 8. Completion checklist

- [ ] OpenAPI contract for v1 and v2
- [ ] URI-based routes
- [ ] Header-based routes with `Vary`
- [ ] Default version documented and tested
- [ ] `Deprecation`, `Sunset` and `Link` headers
- [ ] 400 for unsupported versions
- [ ] Usage metric by version and consumer
- [ ] v1 adapter
- [ ] 410 after retirement
- [ ] Automated tests for P1–P4, N1–N3, F1–F2

---

[Repository index](../../README.md) · [Previous lab](../07-traefik-api-gateway/README.md) · [Next lab](../09-canary-and-blue-green/README.md)
