# Lab 05 – Kong Gateway OSS

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: configuration parses; Compose file is valid
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Run Kong Gateway OSS without a database, defining services, routes, consumers and plugins as reviewable declarative configuration.

### Business scenario

Meridian Pay opens an API to merchants. Merchant onboarding must be a reviewed configuration change, with no Java release.

### Learning outcomes

- Explain services, routes, upstreams, consumers and plugins
- Operate Kong in DB-less mode through Git
- Apply API keys, ACLs, rate limits and request transformation
- State which capabilities are missing from the OSS edition

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8000, 8001
- Basic knowledge of HTTP proxies; Lab 01 is not required

### Technologies

Kong Gateway OSS 3.9.x, Redis, WireMock, decK (optional), Docker Compose. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [spring-cloud-gateway-vs-kong](../../comparison/spring-cloud-gateway-vs-kong.md)
- [kong-vs-apisix](../../comparison/kong-vs-apisix.md)
- [api-security-best-practices](../../docs/security/api-security-best-practices.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  M["Merchant"] -->|"apikey header"| K["Kong proxy :8000"]
  subgraph Kong["Kong OSS, DB-less"]
    K --> P["key-auth, acl,<br/>rate-limiting, request-transformer"]
    P --> U["Upstream with health checks"]
  end
  Y["kong.yml in Git"] -->|"loaded at start or via /config"| K
  P -.-> R[("Redis")]
  U --> A["orders-a"]
  U --> B["orders-b"]
```

### Request flow

```mermaid
sequenceDiagram
  participant M as Merchant
  participant K as Kong
  participant O as Order service
  M->>K: GET /merchant/v1/orders + apikey
  K->>K: Match route
  K->>K: key-auth resolves consumer
  K->>K: acl, then rate-limiting for the consumer
  K->>K: request-transformer adds headers
  K->>O: Proxy to a healthy target
  O-->>K: 200
  K-->>M: 200 + RateLimit headers
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `kong/` | Kong environment settings and operational notes | 8000 |
| `services/` | WireMock mappings acting as order-service instances | - |
| `declarative-config/` | `kong.yml`, the single source of truth for the gateway | - |
| `tests/` | API tests and configuration validation | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /merchant/v1/orders/1001 HTTP/1.1
Host: localhost:8000
apikey: <merchant key>

HTTP/1.1 200 OK
RateLimit-Remaining: 9
```

A missing or unknown key returns `401`; an exceeded quota returns `429`.

Fragment showing the format of `kong.yml` (the complete file is part of the implementation):

```yaml
_format_version: "3.0"
services:
  - name: orders
    host: orders-upstream
    port: 8080
    protocol: http
    routes:
      - name: merchant-orders
        paths: ["/merchant/v1/orders"]
        methods: ["GET", "POST"]
```

## 3. Implementation plan

### Folder structure

```text
05-kong-api-gateway/
├── README.md
├── docker-compose.yml
├── architecture/
├── kong/
├── services/
├── declarative-config/
└── tests/
```

### Configuration files

| File | Purpose |
|---|---|
| `declarative-config/kong.yml` | Services, routes, upstreams, consumers, plugins |
| `services/mappings/*.json` | Backend stubs |
| `.env` (not committed) | API keys, copied from `.env.example`. `kong/start.sh` inserts them, because the key of a `key-auth` credential cannot be a vault reference |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `redis` | `redis:8.12.2-alpine` | default | none |
| `orders-a` | `wiremock/wiremock:3.13.3` | default | none |
| `orders-b` | `wiremock/wiremock:3.13.3` | default | none |
| `kong` | `kong:3.9.5` | default | 8000, 8001 |

### REST endpoints

| Method | Path | Consumer | Policy |
|---|---|---|---|
| GET | `/merchant/v1/orders/{id}` | Any merchant | key-auth, 10/min for basic |
| POST | `/merchant/v1/orders` | Group `writers` | key-auth, acl |
| GET | `/merchant/v1/status` | Public | Rate limit by IP |

### Security requirements

- Bind the Admin API to localhost only. In DB-less mode it is read-only except for `/config`, which replaces everything.
- Enable `hide_credentials` so that keys do not reach the backend.
- Accept keys only in headers, never in query strings.
- Store keys outside Git.

### Error handling requirements

- Kong's native errors are JSON without problem details. Document the format, or normalise with a plugin.
- No route: 404. No healthy target: 503. Upstream timeout: 504.

## 4. Practical exercises

1. **Service and route.** Expose the stub through declarative configuration.
2. **Consumers and keys.** Create two merchants and require `key-auth`.
3. **ACL.** Allow POST only for the `writers` group.
4. **Rate limiting.** Apply different limits per consumer with the `redis` policy; compare with `local`.
5. **Transformation.** Add `X-Merchant-Tier` and remove an internal header.
6. **Health checks.** Configure active and passive checks, stop one target, and observe the traffic.
7. **Configuration pipeline.** Validate with `kong config parse`, reload through `/config` (`kong/reload.sh`), and roll back a faulty change.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i http://localhost:8000/merchant/v1/orders/1001
curl -i -H "apikey: $MERCHANT_A_KEY" http://localhost:8000/merchant/v1/orders/1001
for i in $(seq 1 15); do curl -s -o /dev/null -w "%{http_code}\n" -H "apikey: $MERCHANT_A_KEY" http://localhost:8000/merchant/v1/orders/1001; done
curl -s http://localhost:8001/services
docker compose exec kong kong config parse /kong/declarative/kong.yml
```

PowerShell:

```powershell
$headers = @{ apikey = $env:MERCHANT_A_KEY }
Invoke-RestMethod -Uri http://localhost:8000/merchant/v1/orders/1001 -Headers $headers
```

### Postman scenarios

- Environment per merchant with a secret variable for the key.
- Runner with 15 iterations to observe 429.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Valid key | 200 |
| P2 | Positive | Writer creates an order | 201 |
| P3 | Positive | Backend receives the transformed header, not the key | Verified in WireMock |
| N1 | Negative | No key or wrong key | 401 |
| N2 | Negative | Reader sends POST | 403 |
| N3 | Negative | Quota exceeded | 429 |
| N4 | Negative | Unknown path | 404 |
| F1 | Failure | One target stopped | 200 from the other target |
| F2 | Failure | All targets stopped | 503 |
| F3 | Failure | Invalid configuration posted | Rejected, old configuration stays active |

## 6. Execution

Create a `.env` file in the lab folder first (it is ignored by Git):

```dotenv
MERCHANT_A_KEY=<random value>
MERCHANT_B_KEY=<random value>
```

Docker Compose reads this file, but your shell does not. Set the same variables in the shell before running the test commands.

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/05-kong-api-gateway
docker compose up -d
```

### Health checks

```bash
docker compose ps
docker compose exec kong kong health
```

### URLs

| Purpose | URL |
|---|---|
| Proxy | http://localhost:8000 |
| Admin API (localhost only) | http://localhost:8001 |
| Status | http://localhost:8001/status |

### Run the tests

Tests against the running stack, in the lab folder. Scripts (`*.sh`) need Bash, on Windows Git Bash or WSL, and partly `jq`:

```bash
# all test cases
./tests/smoke.sh --with-failures
# configuration check for CI, needs no running stack
./tests/validate-config.sh
# activates a changed kong.yml without a restart
./kong/reload.sh
```

### Stop and clean up

```bash
docker compose down
# also deletes the data volumes of this lab
docker compose down -v
```

## 7. Architecture review

| Topic | Consideration |
|---|---|
| Design trade-offs | Rich plugins without Java code; custom logic means Lua, Go, Python or JavaScript |
| Production | Several nodes, private Admin API, a decision on patch supply for OSS |
| Scalability | DB-less nodes are independent; roll configuration out in stages |
| Security | OpenID Connect is an Enterprise plugin; OSS offers the `jwt` plugin with manually configured keys |
| Observability | `prometheus` and `opentelemetry` plugins are part of OSS |
| Improvements | decK-based pipeline, mTLS to upstreams, conformance tests |

## 8. Completion checklist

- [ ] Kong running DB-less with a pinned version
- [ ] Services, routes and upstreams
- [ ] Consumers with API keys
- [ ] ACL groups
- [ ] Per-consumer rate limits in Redis
- [ ] Request transformation
- [ ] Active and passive health checks
- [ ] Configuration validation and rollback
- [ ] Admin API restricted to localhost
- [ ] Automated tests for P1–P3, N1–N4, F1–F3

---

[Repository index](../../README.md) · [Previous lab](../04-resilience-and-circuit-breaker/README.md) · [Next lab](../06-apisix-api-gateway/README.md)
