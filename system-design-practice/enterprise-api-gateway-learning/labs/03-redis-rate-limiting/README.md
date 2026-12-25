# Lab 03 – Redis Rate Limiting

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Enforce per-user and per-client quotas that remain correct across several gateway instances, using Redis and a token bucket.

### Business scenario

Meridian Pay sells three API plans. One merchant's faulty script consumed most of the platform's capacity last quarter. Quotas must hold regardless of which gateway instance handles the request.

### Learning outcomes

- Explain token-bucket parameters and calculate allowed bursts
- Choose and combine limit keys
- Return informative 429 responses
- Demonstrate why local counters fail with several instances
- Decide and prove the behaviour when Redis is unavailable

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8080
- Lab 01

### Technologies

Spring Cloud Gateway `RequestRateLimiter`, Spring Data Redis Reactive, Redis, WireMock, Testcontainers, k6. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [rate-limiting](../../docs/resilience/rate-limiting.md)
- [throttling](../../docs/resilience/throttling.md)
- [adr-003-rate-limiting-strategy](../../docs/architecture-decisions/adr-003-rate-limiting-strategy.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] --> G1["gateway-service, instance 1"]
  C --> G2["gateway-service, instance 2"]
  G1 -->|"atomic Lua script"| R[("Redis")]
  G2 -->|"atomic Lua script"| R
  G1 --> B["WireMock backend"]
  G2 --> B
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant R as Redis
  participant B as Backend
  C->>G: GET /api/v1/quotes, X-Client-Id
  G->>G: Resolve key and plan
  G->>R: Execute token bucket script
  alt Tokens left
    R-->>G: allowed, remaining 4
    G->>B: Forward
    B-->>C: 200 + X-RateLimit-Remaining 4
  else No tokens
    R-->>G: denied
    G-->>C: 429 + Retry-After
  end
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `gateway-service/` | Gateway with key resolvers, plan-aware limits and 429 body | 8080 |
| `redis/` | Redis configuration notes: memory limit and eviction policy | 6379 |
| `tests/` | Quota tests and a k6 load script | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
HTTP/1.1 429 Too Many Requests
Content-Type: application/problem+json
Retry-After: 1
X-RateLimit-Remaining: 0
X-RateLimit-Burst-Capacity: 10
X-RateLimit-Replenish-Rate: 5

{"type":"about:blank","title":"Too Many Requests","status":429,"detail":"Quota for plan basic exceeded."}
```

## 3. Implementation plan

### Folder structure

```text
03-redis-rate-limiting/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── redis/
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
| `gateway-service/.../application.yml` | Routes, limiter arguments, Redis connection and timeout |
| `redis/redis.conf` | `maxmemory` and eviction policy |
| `tests/load.js` | k6 scenario |

| Plan | Replenish rate | Burst capacity |
|---|---|---|
| anonymous, by IP | 1/s | 5 |
| basic | 5/s | 10 |
| premium | 50/s | 100 |
| `/api/v1/exports`, any plan | 1 per minute | `burstCapacity` 60 with `requestedTokens` 60 |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `redis` | `redis:8.12.2-alpine` | default | none |
| `backend` | `wiremock/wiremock:3.13.3` | default | none |
| `gateway-service` | Built from source | `app` | 8080 |

### REST endpoints

| Method | Path | Key | Quota |
|---|---|---|---|
| GET | `/api/v1/quotes` | Client ID | By plan |
| GET | `/api/v1/profile` | User ID | 5/s |
| POST | `/api/v1/exports` | Client ID | 1 per minute |
| GET | `/api/v1/public/rates` | IP address | 1/s |

### Security requirements

- Until Lab 02 is integrated, `X-Client-Id` is **simulated identity**. In production derive the key from the validated token or API key.
- Resolve the client IP only through configured trusted proxies.
- Hash or namespace keys so that raw identifiers do not appear in Redis.

### Error handling requirements

- 429 with `Retry-After` and a problem-details body. The built-in filter returns only the status and `X-RateLimit-*` headers, so the rest is implemented here.
- Unresolvable key: 401 for protected routes instead of the default 403.
- Redis failure: the default is fail open. Keep it for quotes, and fail closed with 503 for exports.

## 4. Practical exercises

1. **First limiter.** Apply 5/s with burst 10, send 20 requests, and explain the number accepted.
2. **Key resolvers.** Implement resolvers for user, client and IP, and select one per route.
3. **Informative 429.** Add `Retry-After` and the problem body.
4. **Plan-based quotas.** Resolve the plan from the client and apply different limits.
5. **Distributed proof.** Run two gateway instances (give the second its own host port in a `compose.override.yml`, because 8080 is already bound) and show that the combined limit still holds; then compare with an in-memory limiter.
6. **Redis outage.** Stop Redis under load, record latency and results, then implement both failure modes.
7. **Slow quota.** Implement 1 request per minute using `requestedTokens`.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i -H "X-Client-Id: basic-1" http://localhost:8080/api/v1/quotes
for i in $(seq 1 20); do curl -s -o /dev/null -w "%{http_code}\n" -H "X-Client-Id: basic-1" http://localhost:8080/api/v1/quotes; done | sort | uniq -c
docker compose exec redis redis-cli --scan --pattern 'request_rate_limiter*'
```

PowerShell:

```powershell
1..20 | ForEach-Object -Parallel { curl.exe -s -o NUL -w "%{http_code}`n" -H "X-Client-Id: basic-1" http://localhost:8080/api/v1/quotes } -ThrottleLimit 20 | Group-Object
```

### Postman scenarios

- Collection runner with 20 iterations and no delay; assert that at least one response is 429.
- Assert `Retry-After` is present on every 429.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | One request within quota | 200, remaining decreases |
| P2 | Positive | Burst of 10 on the basic plan | All 200 |
| P3 | Positive | Wait after exhaustion | 200 again |
| P4 | Positive | Premium client at 20/s | All 200 |
| N1 | Negative | 20 immediate requests on the basic plan | About 10 accepted, the rest 429 |
| N2 | Negative | Second export within a minute | 429 |
| N3 | Negative | Protected route without identity | 401 |
| N4 | Negative | Client A exhausted, client B calls | B gets 200 |
| F1 | Failure | Redis stopped, quotes | 200, alert metric increases |
| F2 | Failure | Redis stopped, exports | 503 |
| F3 | Failure | Two gateways, one client | Combined acceptance equals one quota |

Assert ranges and not exact counts, because the bucket refills while the test runs.

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/03-redis-rate-limiting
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
| Redis | Not published; use `docker compose exec redis redis-cli` |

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
# quotas, then a Redis outage
./tests/smoke.sh --with-failures
# load test for one gateway
docker compose run --rm k6
# exercise 5: second gateway on port 8081
docker compose -f docker-compose.yml -f compose.two-instances.yml --profile app up -d --build
# the same quota over both
docker compose run --rm -e BASE_URLS=http://gateway-service:8080,http://gateway-service-2:8080 k6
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
| Design trade-offs | Central accuracy costs a network round trip per request |
| Production | Replicated Redis, eviction policy that does not remove live counters, alerts on limiter errors |
| Scalability | Redis Cluster distributes keys; the built-in script uses a hash tag so both keys share a slot |
| Security | Never trust client-supplied identity for quota keys |
| Observability | 429 rate by route and plan, Redis latency |
| Improvements | Monthly quotas, a local pre-check for hot keys, a usage API for clients |

## 8. Completion checklist

- [ ] Redis-backed limiter on all routes
- [ ] User, client and IP key resolvers
- [ ] Plan-specific quotas
- [ ] Rate-limit headers and `Retry-After`
- [ ] Problem-details body on 429
- [ ] Fail-open and fail-closed behaviour
- [ ] Two-instance consistency proof
- [ ] Sub-1/s quota
- [ ] k6 load script
- [ ] Automated tests for P1–P4, N1–N4, F1–F3

---

[Repository index](../../README.md) · [Previous lab](../02-keycloak-jwt-security/README.md) · [Next lab](../04-resilience-and-circuit-breaker/README.md)
