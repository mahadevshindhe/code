# Lab 06 – Apache APISIX

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: configuration parses; Compose file is valid
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Operate Apache APISIX with etcd and change routing, authentication, limits and traffic weights at runtime without a restart.

### Business scenario

Meridian Pay's promotions team changes routes several times a day during campaigns. Changes must apply within seconds and without dropping connections.

### Learning outcomes

- Explain the roles of APISIX, etcd and the Admin API
- Create routes, upstreams, consumers and plugins dynamically
- Balance and split traffic by weight
- Compare etcd-based and standalone file-based operation

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 9080, 9180
- Basic knowledge of HTTP proxies; Lab 01 is not required

### Technologies

Apache APISIX, etcd, Redis, WireMock, Docker Compose. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [kong-vs-apisix](../../comparison/kong-vs-apisix.md)
- [load-balancing](../../docs/traffic-management/load-balancing.md)
- [traffic-splitting](../../docs/traffic-management/traffic-splitting.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] --> A["APISIX :9080"]
  O["Operator or CI"] -->|"X-API-KEY"| AD["Admin API :9180"]
  AD --> E[("etcd")]
  E -->|"watch, push changes"| A
  A --> P["key-auth, limit-count,<br/>traffic-split"]
  P -->|"90"| V1["promo v1"]
  P -->|"10"| V2["promo v2"]
  P -.-> R[("Redis")]
```

### Request flow

```mermaid
sequenceDiagram
  participant O as Operator
  participant AD as Admin API
  participant E as etcd
  participant A as APISIX worker
  participant C as Client
  O->>AD: PUT /apisix/admin/routes/promo
  AD->>AD: Validate schema
  AD->>E: Store route
  E-->>A: Watch event
  A->>A: Rebuild router in memory
  C->>A: GET /promo/v1/offers
  A-->>C: 200 through the new route
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `apisix/` | `config.yaml` with etcd, Admin API and status settings | 9080 |
| `services/` | WireMock mappings for promo v1 and v2 | - |
| `tests/` | Route provisioning script and API tests | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
PUT /apisix/admin/routes/promo HTTP/1.1
Host: localhost:9180
X-API-KEY: <admin key>
Content-Type: application/json

{"uri":"/promo/v1/*","upstream":{"type":"roundrobin","nodes":{"promo-v1:8080":1}}}
```

The Admin API answers `201` on creation and `200` on update. A client call with a missing key returns `401`.

## 3. Implementation plan

### Folder structure

```text
06-apisix-api-gateway/
├── README.md
├── docker-compose.yml
├── architecture/
├── apisix/
├── services/
└── tests/
```

### Configuration files

| File | Purpose |
|---|---|
| `apisix/config.yaml` | Deployment role, etcd address, admin key from the environment |
| `apisix/resources/*.json` | Route, upstream and consumer definitions kept in Git |
| `services/v1/mappings`, `services/v2/mappings` | Backend stubs |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `etcd` | `quay.io/coreos/etcd:v3.6.18` | default | none |
| `redis` | `redis:8.12.2-alpine` | default | none |
| `promo-v1` | `wiremock/wiremock:3.13.3` | default | none |
| `promo-v1b` | `wiremock/wiremock:3.13.3` | default | none |
| `promo-v2` | `wiremock/wiremock:3.13.3` | default | none |
| `apisix` | `apache/apisix:3.21.0-debian` | default | 9080, 9180 |

### REST endpoints

| Method | Path | Policy |
|---|---|---|
| GET | `/promo/v1/offers` | Public, traffic split |
| GET | `/promo/v1/partner-offers` | `key-auth`, `limit-count` with Redis |
| POST | `/promo/v1/redemptions` | `key-auth`, `limit-req` |

### Security requirements

- Replace the default admin key and publish port 9180 on localhost only.
- etcd contains the entire configuration, including credentials. Never publish it, and use TLS and authentication in production.
- Review every dynamic change: keep definitions in Git and let CI call the Admin API.

### Error handling requirements

- Set `rejected_code` to 429 for limit plugins, because their default is 503.
- No route: 404. Upstream unavailable: 502 or 503. Timeout: 504.
- The Admin API returns 400 for a schema violation, and the previous configuration remains.

## 4. Practical exercises

1. **Route and upstream.** Create both through the Admin API and measure the time until they take effect.
2. **Consumers.** Add a partner with `key-auth` and confirm anonymous calls fail.
3. **Limiting.** Apply `limit-count` with the `redis` policy and `limit-req` for smoothing; compare the effects.
4. **Load balancing.** Compare `roundrobin`, `least_conn` and `chash` on two nodes.
5. **Traffic split.** Move from 90/10 to 50/50 to 0/100 without a restart while a load test runs.
6. **Control-plane loss.** Stop etcd and determine what still works, and what happens when APISIX restarts.
7. **Standalone mode.** Reproduce the routes in `apisix.yaml` and compare the operating model.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i http://localhost:9180/apisix/admin/routes -H "X-API-KEY: $APISIX_ADMIN_KEY"
curl -i http://localhost:9080/promo/v1/offers
curl -i -H "apikey: $PARTNER_KEY" http://localhost:9080/promo/v1/partner-offers
for i in $(seq 1 100); do curl -s http://localhost:9080/promo/v1/offers | jq -r .version; done | sort | uniq -c
```

PowerShell:

```powershell
$h = @{ 'X-API-KEY' = $env:APISIX_ADMIN_KEY }
Invoke-RestMethod -Uri http://localhost:9180/apisix/admin/routes -Headers $h
1..100 | ForEach-Object { (Invoke-RestMethod http://localhost:9080/promo/v1/offers).version } | Group-Object
```

### Postman scenarios

- Folder "Admin" with the admin key as a secret variable; folder "Client" with the partner key.
- Order: create upstream, create route, call, change weights, call again.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | New route via the Admin API | 201, usable within seconds |
| P2 | Positive | Partner with valid key | 200 |
| P3 | Positive | 90/10 split over 1,000 requests | About 10% v2, within tolerance |
| N1 | Negative | Missing or wrong partner key | 401 |
| N2 | Negative | Quota exceeded | 429 |
| N3 | Negative | Admin API without key | 401 |
| N4 | Negative | Invalid route JSON | 400, existing routes unchanged |
| F1 | Failure | One upstream node stopped | Requests served by the other node |
| F2 | Failure | etcd stopped | Existing routes keep working; changes fail |

## 6. Execution

Create a `.env` file in the lab folder first (it is ignored by Git):

```dotenv
APISIX_ADMIN_KEY=<random value>
PARTNER_KEY=<random value>
```

Docker Compose reads this file, but your shell does not. Set the same variables in the shell before running the test commands.

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/06-apisix-api-gateway
docker compose up -d
```

Then create the routes. Without this step every call returns 404:

```bash
./apisix/provision.sh
```

### Health checks

```bash
docker compose ps
docker compose exec etcd etcdctl endpoint health
```

### URLs

| Purpose | URL |
|---|---|
| Proxy | http://localhost:9080 |
| Admin API (localhost only) | http://localhost:9180/apisix/admin/routes |

### Run the tests

Tests against the running stack, in the lab folder. Scripts (`*.sh`) need Bash, on Windows Git Bash or WSL, and partly `jq`:

```bash
# creates upstreams, consumer and routes; required once
./apisix/provision.sh
# all test cases
./tests/smoke.sh --with-failures
# exercise 5: 50% to v2
./apisix/split.sh 50
# exercise 7: standalone mode
docker compose -f docker-compose.yml -f compose.standalone.yml up -d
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
| Design trade-offs | Fast dynamic change versus operating an etcd cluster |
| Production | Decoupled deployment, etcd with TLS and backup, private Admin API |
| Scalability | Data-plane nodes are stateless; etcd carries only configuration |
| Security | Protect admin key and etcd; `openid-connect` is available in the open-source project |
| Observability | `prometheus` and `opentelemetry` plugins |
| Improvements | Declarative synchronisation, Java plugin runner evaluation |

## 8. Completion checklist

- [ ] APISIX and etcd with pinned versions
- [ ] Admin key supplied by environment
- [ ] Routes and upstreams
- [ ] Consumers with key authentication
- [ ] Redis-backed limit with status 429
- [ ] Load-balancing comparison
- [ ] Traffic split changed under load
- [ ] etcd failure demonstrated
- [ ] Definitions stored in Git
- [ ] Automated tests for P1–P3, N1–N4, F1–F2

---

[Repository index](../../README.md) · [Previous lab](../05-kong-api-gateway/README.md) · [Next lab](../07-traefik-api-gateway/README.md)
