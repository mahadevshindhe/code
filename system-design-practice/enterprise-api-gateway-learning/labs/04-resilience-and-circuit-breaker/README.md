# Lab 04 – Resilience and Circuit Breaker

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Contain downstream failure with timeouts, retries, circuit breakers, bulkheads and honest fallbacks, and prove recovery through controlled faults.

### Business scenario

A slow recommendation service recently caused a complete outage of Meridian Pay's app: it occupied all gateway connections. Payments must remain available when any less important service fails.

### Learning outcomes

- Calculate a timeout budget that includes retries
- Tune a breaker and observe every state
- Order filters deliberately and explain the effect
- Size a bulkhead with Little's Law
- Design a fallback that does not mislead clients

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8090, 8080
- Lab 01

### Technologies

Spring Cloud Gateway, Spring Cloud CircuitBreaker, Resilience4j, WireMock, Micrometer, k6. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [circuit-breaker](../../docs/resilience/circuit-breaker.md)
- [retry-and-timeout](../../docs/resilience/retry-and-timeout.md)
- [bulkhead-pattern](../../docs/resilience/bulkhead-pattern.md)
- [fault-tolerance](../../docs/resilience/fault-tolerance.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] --> G["gateway-service"]
  subgraph pol["Per-route policy"]
    B["Bulkhead"] --> CB["Circuit breaker"] --> R["Retry"] --> T["Timeout"]
  end
  G --> B
  T --> P["payment stub"]
  T --> X["recommendation stub<br/>fault injection"]
  CB -.->|"open"| F["Fallback handler"]
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant S as Recommendation service
  C->>G: GET /recommendations
  G->>S: Attempt 1
  S--xG: Timeout
  G->>S: Attempt 2
  S--xG: Timeout
  G->>G: Record failure, threshold reached, open
  G-->>C: 200 degraded fallback
  C->>G: Next request
  G-->>C: Immediate fallback, no downstream call
  Note over G: After the wait duration: half-open trial calls
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `gateway-service/` | Gateway with resilience policy per route and fallback handlers | 8080 |
| `downstream-services/` | WireMock mappings that simulate success, delay, errors and flapping | 8090 |
| `tests/` | Fault scenarios and a k6 load script | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api/v1/recommendations HTTP/1.1

HTTP/1.1 200 OK
X-Degraded: true

{"items":[],"degraded":true}
```

```http
POST /api/v1/payments HTTP/1.1

HTTP/1.1 503 Service Unavailable
Retry-After: 10
Content-Type: application/problem+json

{"type":"about:blank","title":"Service Unavailable","status":503,"detail":"Payments are temporarily unavailable. No charge was made by this attempt."}
```

Return the statement "no charge was made" only when the breaker rejected the call before it was sent. After a timeout the outcome is unknown, and the response must say so.

## 3. Implementation plan

### Folder structure

```text
04-resilience-and-circuit-breaker/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── downstream-services/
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
| `gateway-service/.../application.yml` | Route filters, Resilience4j instances, timeouts |
| `downstream-services/mappings/*.json` | Stub behaviour and scenarios |
| `tests/faults.js` | k6 load with latency thresholds |

| Route | Timeout per try | Attempts | Breaker | Bulkhead |
|---|---|---|---|---|
| payments POST | 3 s | 1 | 50% of 20 calls, 10 s open | 60 |
| orders GET | 1 s | 2 | 50% of 20 calls, 10 s open | 40 |
| recommendations GET | 300 ms | 2 | 50% of 10 calls, 5 s open | 10 |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `downstream` | `wiremock/wiremock:3.13.3` | default | 8090 |
| `gateway-service` | Built from source | `app` | 8080 |

### REST endpoints

| Method | Path | Fallback |
|---|---|---|
| GET | `/api/v1/recommendations` | 200 with empty list, marked degraded |
| GET | `/api/v1/orders/{id}` | 503 |
| POST | `/api/v1/payments` | 503, never a false success |

### Security requirements

- Fallback routes must not be reachable directly from outside.
- Circuit-breaker state endpoints stay on the private management port.
- WireMock's admin API can change behaviour; publish it on localhost only.

### Error handling requirements

- Timeout: 504. Open breaker or full bulkhead: 503 with `Retry-After`.
- Configure the breaker to count 500, 502, 503 and 504 as failures and to ignore 4xx.
- Set the time limiter above the full retry budget; its default is 1 second.

## 4. Practical exercises

1. **Timeout.** Delay the stub by 5 s and compare behaviour without and with a response timeout.
2. **Retry safely.** Retry GET on 503 with backoff and jitter, and count downstream calls in WireMock. Confirm that POST is called exactly once.
3. **Breaker.** Drive it through closed, open and half-open, recording state metrics.
4. **Filter order.** Swap `Retry` and `CircuitBreaker` and explain the difference in recorded calls.
5. **Bulkhead.** Limit recommendations to 10 concurrent calls, saturate them, and show that payment latency stays unchanged.
6. **Fallback honesty.** Implement the three fallbacks and review each from the client's perspective.
7. **Recovery.** Restore the stub under load and measure the time until normal service.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i http://localhost:8080/api/v1/recommendations
curl -s -X POST http://localhost:8090/__admin/scenarios/reset
curl -s -X POST http://localhost:8090/__admin/settings -H "Content-Type: application/json" -d '{"fixedDelay":5000}'
curl -s http://localhost:8090/__admin/requests/count -X POST -H "Content-Type: application/json" -d '{"method":"POST","urlPath":"/payments"}'
```

PowerShell:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8090/__admin/settings -ContentType 'application/json' -Body '{"fixedDelay":5000}'
Measure-Command { curl.exe -s http://localhost:8080/api/v1/recommendations }
```

### Postman scenarios

- One folder per fault: slow, error, flapping, recovered. Each sets the stub first.
- Assert response time as well as status.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Healthy downstream | 200, breaker closed |
| P2 | Positive | One 503, then success, on GET | 200 after retry |
| N1 | Negative | Downstream 400 | 400, no retry, not counted as failure |
| N2 | Negative | POST times out | 504, exactly one downstream call |
| N3 | Negative | 11th concurrent recommendation | 503 or degraded response at once |
| F1 | Failure | 100% errors | Breaker opens, response under 50 ms |
| F2 | Failure | Slow downstream | Slow-call threshold opens the breaker |
| F3 | Failure | Recommendations stalled | Payment p95 unchanged |
| F4 | Recovery | Stub restored | Half-open, then closed |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/04-resilience-and-circuit-breaker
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
| WireMock admin | http://localhost:8090/__admin |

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
# timeouts, retries, breaker and recovery
./tests/smoke.sh
# isolation under load (F3)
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
| Design trade-offs | Sensitive thresholds react quickly but open on noise |
| Production | Derive values from measured latency; run regular failure drills |
| Scalability | Breaker and bulkhead state is per instance; total concurrency grows with instances |
| Security | Fallbacks must not bypass authorisation |
| Observability | Breaker state, retry count and rejected calls by route |
| Improvements | Retry budgets, adaptive concurrency, automated chaos tests |

## 8. Completion checklist

- [ ] Per-route connect and response timeouts
- [ ] Safe retry with backoff and jitter
- [ ] No retry of POST
- [ ] Circuit breaker with failure and slow-call thresholds
- [ ] Bulkhead per route
- [ ] Three fallback behaviours
- [ ] Fault-injection stubs
- [ ] Isolation proven under load
- [ ] Recovery measured
- [ ] Automated tests for P1–P2, N1–N3, F1–F4

---

[Repository index](../../README.md) · [Previous lab](../03-redis-rate-limiting/README.md) · [Next lab](../05-kong-api-gateway/README.md)
