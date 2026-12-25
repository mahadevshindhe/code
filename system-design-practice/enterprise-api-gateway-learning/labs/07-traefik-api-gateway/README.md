# Lab 07 – Traefik Proxy

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: configuration parses; Compose file is valid
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Use Traefik Proxy with the Docker provider so that services become routable when their containers start, including middleware, TLS and load balancing.

### Business scenario

Meridian Pay's internal tools team starts and removes small services daily. Nobody should edit a gateway file for each one, yet nothing may be exposed by accident.

### Learning outcomes

- Explain entry points, routers, middlewares, services and providers
- Route through container labels with explicit opt-in
- Terminate TLS with a local certificate
- Judge where Traefik Proxy OSS stops and an API gateway begins

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8088, 8443, 8089
- Basic knowledge of Docker labels and TLS certificates

### Technologies

Traefik Proxy v3, Docker provider, `traefik/whoami`, mkcert or OpenSSL. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [traefik-vs-other-gateways](../../comparison/traefik-vs-other-gateways.md)
- [service-discovery](../../docs/architecture/service-discovery.md)
- [reverse-proxy-vs-api-gateway](../../docs/fundamentals/reverse-proxy-vs-api-gateway.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] -->|":8443 TLS"| T["Traefik"]
  SP["Docker socket"] -->|"events"| T
  T --> R["Routers and middlewares"]
  R --> A["catalog replica 1"]
  R --> B["catalog replica 2"]
  R --> AD["admin tool, basicAuth"]
  N["container without label"] -. "not exposed" .- T
```

### Request flow

```mermaid
sequenceDiagram
  participant D as Docker
  participant T as Traefik
  participant C as Client
  participant S as Catalog container
  D-->>T: Container started, labels
  T->>T: Create router, middleware, service
  C->>T: GET https://catalog.localhost:8443/api
  T->>T: Terminate TLS, match Host and PathPrefix
  T->>T: stripPrefix, headers, rateLimit
  T->>S: Proxy
  S-->>C: 200
  D-->>T: Container stopped
  T->>T: Remove server from the pool
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `traefik/` | Static configuration, dynamic TLS and weighted services, local certificates (not committed) | 8088 |
| `services/` | Notes and labels for the demo services | - |
| `tests/` | Routing, TLS and discovery tests | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api HTTP/1.1
Host: catalog.localhost

HTTP/1.1 200 OK

Hostname: 3f1c0f0f2a11
```

Label format:

```yaml
labels:
  - traefik.enable=true
  - traefik.http.routers.catalog.rule=Host(`catalog.localhost`) && PathPrefix(`/api`)
  - traefik.http.routers.catalog.entrypoints=websecure
  - traefik.http.routers.catalog.tls=true
```

## 3. Implementation plan

### Folder structure

```text
07-traefik-api-gateway/
├── README.md
├── docker-compose.yml
├── architecture/
├── traefik/
├── services/
└── tests/
```

### Configuration files

| File | Purpose |
|---|---|
| `traefik/traefik.yml` | Entry points, providers, access log |
| `traefik/dynamic/tls.yml` | Certificates and TLS options |
| `traefik/dynamic/weighted.yml` | Weighted services for exercise 7, `https://weighted.localhost:8443` |
| `traefik/dynamic/middlewares.yml` | Shared middlewares: error body, basic authentication, IP list, `forwardAuth` |
| `traefik/setup.sh` | Creates certificates and the admin password in `traefik/certs/`, ignored by Git |
| `docker-compose.yml` | Labels per service |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `traefik` | `traefik:v3.8.3` | default | 8088, 8443, 8089 |
| `catalog` | `traefik/whoami:v1.11.0` | default | none |
| `catalog-v2` | `traefik/whoami:v1.11.0` | default | none |
| `admin` | `traefik/whoami:v1.11.0` | default | none |
| `stub` | `wiremock/wiremock:3.13.3` | default | none |
| `hidden` | `traefik/whoami:v1.11.0` | default | none |

### REST endpoints

| Host | Path | Middleware |
|---|---|---|
| `catalog.localhost` | `/api` | `stripPrefix`, `headers`, `rateLimit` |
| `admin.localhost` | `/` | `basicAuth`, `ipAllowList` |
| `localhost:8088` | any | Redirect to HTTPS |

### Security requirements

- `exposedByDefault=false`; every service opts in.
- The Docker socket gives root-equivalent access to the host. Mounting it read-only does **not** restrict API calls; use a filtering socket proxy outside the lab.
- Do not enable the insecure dashboard outside localhost.
- Minimum TLS 1.2; never commit private keys.

### Error handling requirements

- No matching router: 404. No healthy server: 503. Rate limit: 429. Failed authentication: 401.
- Use the `errors` middleware for a uniform error page or body.

## 4. Practical exercises

1. **Discovery.** Start a labelled and an unlabelled container; prove that only the first is reachable.
2. **Routing rules.** Combine `Host`, `PathPrefix` and `Header`, and resolve an overlap with `priority`.
3. **Middleware chain.** Apply `stripPrefix`, `headers` and `rateLimit` in the right order.
4. **TLS.** Create a local certificate, terminate TLS, and redirect HTTP to HTTPS.
5. **Load balancing.** Scale to three replicas and watch the distribution; add an HTTP health check.
6. **Forward authentication.** Delegate authentication to an external service with `forwardAuth`.
7. **Weighted service.** Split 80/20 using the file provider.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i --resolve catalog.localhost:8443:127.0.0.1 -k https://catalog.localhost:8443/api
curl -i -H "Host: catalog.localhost" http://localhost:8088/api
docker compose up -d --scale catalog=3
for i in $(seq 1 9); do curl -sk --resolve catalog.localhost:8443:127.0.0.1 https://catalog.localhost:8443/api | grep Hostname; done
```

PowerShell:

```powershell
docker compose up -d --scale catalog=3
1..9 | ForEach-Object { curl.exe -sk --resolve catalog.localhost:8443:127.0.0.1 https://catalog.localhost:8443/api | Select-String Hostname }
```

### Postman scenarios

- Send requests to `https://localhost:8443` with an explicit `Host` header.
- Import the local CA instead of disabling certificate verification.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Labelled service | 200 |
| P2 | Positive | Three replicas | Three different hostnames |
| P3 | Positive | HTTP request | 301 or 308 to HTTPS |
| N1 | Negative | Unlabelled container | 404 |
| N2 | Negative | Admin tool without credentials | 401 |
| N3 | Negative | TLS 1.1 client | Handshake fails |
| N4 | Negative | Rate exceeded | 429 |
| F1 | Failure | One replica stopped | Requests continue |
| F2 | Failure | All replicas stopped | 404 when the router disappears with the containers; explain why it is not 503 |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/07-traefik-api-gateway
docker compose up -d
```

Before the first start, create the local certificates and the admin password. The script prints the password. On Windows run it in Git Bash or WSL:

```bash
./traefik/setup.sh
```

### Health checks

```bash
docker compose ps
docker compose logs traefik
```

### URLs

| Purpose | URL |
|---|---|
| HTTP | http://localhost:8088 |
| HTTPS | https://catalog.localhost:8443/api |
| Dashboard (localhost only) | http://localhost:8089/dashboard/ |

### Run the tests

Tests against the running stack, in the lab folder. Scripts (`*.sh`) need Bash, on Windows Git Bash or WSL, and partly `jq`:

```bash
# all test cases; also scales the catalog to three
ADMIN_PASSWORD=<password> ./tests/smoke.sh --with-failures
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
| Design trade-offs | Minimal routing effort versus limited consumer management |
| Production | Socket proxy or Kubernetes provider, automated certificates |
| Scalability | Several instances need a plan for certificates and rate limits |
| Security | Labels are configuration: whoever starts a container can publish a route |
| Observability | Access log, Prometheus metrics and OpenTelemetry in OSS |
| Improvements | Combine with an API gateway behind it, or `forwardAuth` with Keycloak |

## 8. Completion checklist

- [ ] Traefik with a pinned version
- [ ] Docker provider with explicit opt-in
- [ ] Host and path routing
- [ ] Middleware chain
- [ ] TLS termination and HTTP redirect
- [ ] Load balancing over replicas
- [ ] Health checks
- [ ] Forward authentication
- [ ] Weighted service
- [ ] Automated tests for P1–P3, N1–N4, F1–F2

---

[Repository index](../../README.md) · [Previous lab](../06-apisix-api-gateway/README.md) · [Next lab](../08-api-versioning/README.md)
