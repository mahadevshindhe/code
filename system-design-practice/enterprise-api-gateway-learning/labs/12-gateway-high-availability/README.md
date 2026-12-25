# Lab 12 – Gateway High Availability

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Run several gateway instances behind a load balancer and prove, under load, that instance loss, deployments and bad configuration do not cause an outage.

### Business scenario

Meridian Pay promises 99.95% monthly availability, about 22 minutes of downtime. One gateway restart per deployment already consumes a noticeable part of that.

### Learning outcomes

- Configure liveness and readiness correctly
- Calculate failure detection time
- Perform a rolling update without failed requests
- Share only the state that must be shared
- Describe which failures remain in a single-host lab

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8080
- Labs 01 and 03

### Technologies

Spring Cloud Gateway, Nginx as load balancer, Redis, WireMock, k6. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [gateway-high-availability](../../docs/architecture/gateway-high-availability.md)
- [gateway-scaling](../../docs/architecture/gateway-scaling.md)
- [adr-004-gateway-high-availability](../../docs/architecture-decisions/adr-004-gateway-high-availability.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  L["k6 load"] --> N["Nginx :8080"]
  N --> G1["gateway-1"]
  N --> G2["gateway-2"]
  N --> G3["gateway-3"]
  G1 & G2 & G3 --> R[("Redis")]
  G1 & G2 & G3 --> B["Backend stub"]
```

### Request flow

```mermaid
sequenceDiagram
  participant N as Load balancer
  participant G1 as Gateway 1
  participant G2 as Gateway 2
  N->>G1: Request
  G1--xN: Connection fails
  N->>N: Mark gateway 1 as failed
  N->>G2: Retry idempotent request
  G2-->>N: 200
  Note over N,G2: Traffic continues on the remaining instances
  G1-->>N: Healthy again after restart
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Topology, detection time and drain sequence | - |
| `gateway-service/` | Stateless gateway with probes and graceful shutdown | 8080 |
| `nginx/` | Load-balancer configuration | 8080 |
| `services/` | WireMock mappings for the backend | - |
| `tests/` | k6 load and failure scripts | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api/v1/quotes HTTP/1.1
Host: localhost:8080

HTTP/1.1 200 OK
X-Gateway-Instance: gateway-2
```

`X-Gateway-Instance` is for the lab. Do not disclose instance names in production.

## 3. Implementation plan

### Folder structure

```text
12-gateway-high-availability/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── nginx/
├── services/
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
| `nginx/nginx.conf` | Upstream, passive checks, retry rules, timeouts |
| `gateway-service/.../application.yml` | Probes, graceful shutdown, configuration import |
| `tests/failover.js` | Load with availability threshold |
| `gateway-config/routes.yml` (optional) | Replaces the routes of the application at start-up; example for exercise 6 in the same folder |

Nginx open source supports only **passive** health checks (`max_fails`, `fail_timeout`). Active checks require the commercial edition or another balancer.

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `redis` | `redis:8.12.2-alpine` | default | none |
| `backend` | `wiremock/wiremock:3.13.3` | default | none |
| `gateway-service` | Built from source | `app` | none |
| `nginx` | `nginx:1.30-alpine` | `app` | 8080 |

### REST endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/quotes` | Load test |
| POST | `/api/v1/exports` | Non-idempotent call, never retried by the balancer |
| GET | `/actuator/health/readiness` | Internal check |
| GET | `/actuator/health/liveness` | Internal check |

### Security requirements

- The load balancer is the only trusted proxy; configure gateways accordingly.
- Do not publish gateway instances directly.
- Load configuration secrets from the environment or a secret store.

### Error handling requirements

- No gateway available: 502 or 503 from the balancer with a static problem body.
- During drain, new requests go to other instances and running requests finish.
- Retry only idempotent requests; do not enable `non_idempotent`.

## 4. Practical exercises

1. **Three instances.** Start them and check the distribution.
2. **Instance loss.** Kill one under load and count failed requests. Explain each.
3. **Probes.** Let liveness depend on Redis on a branch, stop Redis, observe the restarts, then correct it.
4. **Rolling update.** Replace the instances one by one with drain and no failed requests.
5. **Shared state.** Compare rate limits in memory and in Redis over three instances.
6. **Configuration.** Roll a faulty route out to one instance, detect it, and stop the rollout.
7. **Capacity.** Determine the load at which two remaining instances still meet the latency objective.

## 5. Testing

### cURL commands

Bash:

```bash
for i in $(seq 1 30); do curl -s -D - -o /dev/null http://localhost:8080/api/v1/quotes | grep -i x-gateway-instance; done | sort | uniq -c
docker compose --profile app up -d --scale gateway-service=3
docker compose --profile app kill --signal SIGKILL gateway-service
```

PowerShell:

```powershell
1..30 | ForEach-Object { (Invoke-WebRequest http://localhost:8080/api/v1/quotes).Headers['X-Gateway-Instance'] } | Group-Object
docker compose --profile app ps
```

### Postman scenarios

- Runner with 200 iterations while an instance is stopped manually; all must succeed.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Normal load | All instances receive traffic |
| P2 | Positive | Rolling update | 0 failed requests |
| P3 | Positive | Rate limit over three instances | One combined quota |
| N1 | Negative | Direct call to an instance from the host | Connection refused |
| N2 | Negative | POST whose instance fails | One error, no duplicate |
| F1 | Failure | One instance killed | Error rate under 0.1% for GET |
| F2 | Failure | Two instances killed | Service continues with higher latency |
| F3 | Failure | Redis stopped | No gateway restarts |
| F4 | Failure | Faulty configuration on one instance | Rollout stops |

`docker compose kill gateway-service` affects **all** replicas. To remove one, use `docker kill <container name>` with a name from `docker compose ps`.

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/12-gateway-high-availability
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
| Entry point | http://localhost:8080 |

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
# distribution, shared quota, outages
./tests/smoke.sh --with-failures
# load; meanwhile kill an instance or start the next command
docker compose run --rm k6
# replaces the gateways one by one
./tests/rolling-update.sh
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
| Design trade-offs | More redundancy costs more and does not address shared faults |
| Production | At least two zones, managed load balancer, placement rules |
| Scalability | Check Redis and backend limits when adding instances |
| Security | Correct trusted-proxy chain |
| Observability | Metrics by instance, alerts on lost redundancy |
| Improvements | Autoscaling, Kubernetes deployment, multi-region plan |

## 8. Completion checklist

- [ ] Three stateless gateway instances
- [ ] Load balancer with failure detection
- [ ] Separate liveness and readiness
- [ ] Graceful shutdown with drain
- [ ] Rolling update without failed requests
- [ ] Rate limit shared across instances
- [ ] Instance loss under load measured
- [ ] Staged configuration rollout
- [ ] Capacity after instance loss determined
- [ ] Automated tests for P1–P3, N1–N2, F1–F4

---

[Repository index](../../README.md) · [Previous lab](../11-distributed-tracing/README.md) · [Next lab](../13-enterprise-api-platform/README.md)
