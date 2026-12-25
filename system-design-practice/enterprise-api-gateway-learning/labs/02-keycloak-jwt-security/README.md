# Lab 02 – Keycloak and JWT Security

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Protect the gateway and a downstream service with Keycloak-issued JWTs, including role mapping, audience validation, public endpoints and expiry handling.

### Business scenario

Meridian Pay must open customer data to its app and to support administrators. An audit found that internal services accept any request on the network, so token validation must happen at the gateway **and** in the service.

### Learning outcomes

- Model a realm, clients, roles and an audience mapper
- Validate signature, issuer, audience and expiry
- Map Keycloak realm roles to Spring authorities in a reactive gateway
- Distinguish 401 from 403 and object-level denial

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 8180, 8080
- Lab 01

### Technologies

Keycloak, PostgreSQL, Spring Security OAuth2 Resource Server, Spring Cloud Gateway, Testcontainers. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [keycloak-integration](../../docs/security/keycloak-integration.md)
- [oidc-and-jwt](../../docs/security/oidc-and-jwt.md)
- [authentication-vs-authorization](../../docs/security/authentication-vs-authorization.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] -->|"1 login, get token"| K["Keycloak :8180"]
  C -->|"2 Bearer token"| G["gateway-service :8080"]
  G -->|"JWKS"| K
  G -->|"3 same token"| CS["customer-service"]
  CS -->|"JWKS"| K
  K --> DB[("PostgreSQL")]
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant K as Keycloak
  participant G as Gateway
  participant S as Customer service
  C->>K: Request token
  K-->>C: Access token, 5 minutes
  C->>G: GET /api/v1/customers/me + Bearer
  G->>K: Fetch JWKS, first use only
  G->>G: Check signature, iss, aud, exp, role
  alt Invalid or expired
    G-->>C: 401 WWW-Authenticate
  else Role missing
    G-->>C: 403
  else Allowed
    G->>S: Forward with token
    S->>S: Validate again, check ownership
    S-->>C: 200
  end
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Decisions, failure behaviour and trust boundaries | - |
| `keycloak/` | Realm export imported at start-up: realm, clients, roles, test users, audience mapper | 8180 |
| `gateway-service/` | Lab 01 gateway plus resource-server security and coarse role rules | 8080 |
| `customer-service/` | Resource server that validates tokens again and checks ownership | 8081 |
| `tests/` | Token-based test suite with one test user per role | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
GET /api/v1/customers HTTP/1.1
Authorization: Bearer <customer token>

HTTP/1.1 403 Forbidden
Content-Type: application/problem+json

{"type":"about:blank","title":"Forbidden","status":403,"detail":"You do not have the required role."}
```

```http
GET /api/v1/customers/me HTTP/1.1
Authorization: Bearer <expired token>

HTTP/1.1 401 Unauthorized
WWW-Authenticate: Bearer error="invalid_token"
```

## 3. Implementation plan

### Folder structure

```text
02-keycloak-jwt-security/
├── README.md
├── docker-compose.yml
├── architecture/
├── keycloak/
├── gateway-service/
├── customer-service/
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
| `keycloak/gateway-lab-realm.json` | Realm import, containing no production secrets |
| `gateway-service/.../application.yml` | `issuer-uri`, `jwk-set-uri`, `audiences` |
| `customer-service/.../application.yml` | The same validation settings |
| `.env` (optional, not committed) | `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_DB_PASSWORD`, `MERIDIAN_BATCH_SECRET`; defaults: `lab-only` |

Realm contents to create:

| Item | Value |
|---|---|
| Realm | `gateway-lab`, access-token lifespan 5 minutes |
| Client `meridian-app` | Public, authorization code with PKCE (S256) |
| Client `meridian-batch` | Confidential, client credentials only |
| Client `meridian-cli` | Lab only: direct access grant, so cURL can obtain a token |
| Audience mapper | Adds `meridian-api` to `aud` |
| Realm roles | `customer`, `admin` |
| Users | `alice` (customer), `bob` (customer), `carol` (admin) |

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `keycloak-db` | `postgres:18.7-alpine` | default | none |
| `keycloak` | `quay.io/keycloak/keycloak:26.8.4` | default | 8180 |
| `gateway-service` | Built from source | `app` | 8080 |
| `customer-service` | Built from source | `app` | none |

### REST endpoints

| Method | Path | Access |
|---|---|---|
| GET | `/api/v1/public/info` | Public |
| GET | `/api/v1/customers/me` | `customer` or `admin` |
| GET | `/api/v1/customers/{id}` | Owner or `admin` |
| GET | `/api/v1/customers` | `admin` |
| DELETE | `/api/v1/customers/{id}` | `admin` |

### Security requirements

- Deny by default at both layers; list public paths explicitly.
- Validate `iss` and `aud` as well as the signature.
- Stateless: no HTTP session. CSRF protection can be disabled because no cookies carry authentication.
- Fixed public issuer `http://localhost:8180/realms/gateway-lab`, with keys fetched over the internal hostname.
- The direct access grant exists only for command-line convenience. Never enable it in production.

### Error handling requirements

- 401 with `WWW-Authenticate` for missing, malformed, expired or wrong-audience tokens.
- 403 for a valid token without the role.
- 404 when a customer requests another customer's record, so that existence is not disclosed.
- Do not explain *which* validation failed beyond the standard error code.

## 4. Practical exercises

1. **Realm as code.** Build the realm in the console, export it, remove secrets, and import it at start-up.
2. **Role mapping.** Watch every role check return 403, then add a converter for `realm_access.roles`.
3. **Audience.** Obtain a token without the mapper and confirm it is rejected.
4. **Ownership.** As `alice`, request `bob`'s record, first without and then with the ownership check.
5. **Expiry.** Set the lifespan to one minute and observe the default clock skew when a token expires.
6. **Key rotation.** Rotate the realm key and verify that old tokens still work and new tokens are accepted without a restart.
7. **Outage.** Stop Keycloak and determine which calls continue to work, and for how long.

## 5. Testing

### cURL commands

Bash:

```bash
TOKEN=$(curl -s -X POST http://localhost:8180/realms/gateway-lab/protocol/openid-connect/token -d grant_type=password -d client_id=meridian-cli -d username=alice -d password=alice-lab-only | jq -r .access_token)
curl -i http://localhost:8080/api/v1/public/info
curl -i http://localhost:8080/api/v1/customers/me
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/customers/me
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/customers
```

PowerShell:

```powershell
$form = @{ grant_type = 'password'; client_id = 'meridian-cli'; username = 'alice'; password = 'alice-lab-only' }
$token = (Invoke-RestMethod -Method Post -Uri http://localhost:8180/realms/gateway-lab/protocol/openid-connect/token -Body $form).access_token
Invoke-RestMethod -Uri http://localhost:8080/api/v1/customers/me -Headers @{ Authorization = "Bearer $token" }
```

### Postman scenarios

- Use the OAuth 2.0 helper with authorization code and PKCE for `meridian-app`.
- One environment per user role.
- A pre-request script renews the token when it is about to expire.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Public endpoint without token | 200 |
| P2 | Positive | `alice` reads `/customers/me` | 200 |
| P3 | Positive | `carol` lists customers | 200 |
| N1 | Negative | No token | 401 |
| N2 | Negative | Altered signature | 401 |
| N3 | Negative | Expired token | 401 |
| N4 | Negative | Wrong audience | 401 |
| N5 | Negative | `alice` lists customers | 403 |
| N6 | Negative | `alice` reads `bob`'s record | 404 |
| N7 | Negative | Direct call to the service inside the network without token | 401 |
| F1 | Failure | Keycloak stopped, keys cached, valid token | 200 |
| F2 | Failure | Keycloak stopped before the first request | Not 200, and never accepted unverified |

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/02-keycloak-jwt-security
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
| Keycloak console | http://localhost:8180 |
| Realm metadata | http://localhost:8180/realms/gateway-lab/.well-known/openid-configuration |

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
# also stops Keycloak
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
| Design trade-offs | Short tokens limit exposure but increase load on Keycloak |
| Production | Keycloak in production mode with TLS, two or more nodes and an external database |
| Scalability | Validation is local, so it scales with gateways |
| Security | Consider DPoP or mTLS-bound tokens for payments; keep browser tokens in a BFF |
| Observability | Count 401 and 403 by route and reason; never log tokens |
| Improvements | Token exchange, step-up authentication, automated realm configuration |

## 8. Completion checklist

- [ ] Realm import with clients, roles and users
- [ ] Audience mapper and audience validation
- [ ] Role converter in gateway and service
- [ ] Public, customer and admin endpoints
- [ ] Service-level validation and ownership check
- [ ] 401 and 403 as problem details
- [ ] Key rotation demonstrated
- [ ] Expiry behaviour demonstrated
- [ ] Secrets supplied through environment variables
- [ ] Automated tests for P1–P3, N1–N7, F1–F2

---

[Repository index](../../README.md) · [Previous lab](../01-spring-cloud-gateway/README.md) · [Next lab](../03-redis-rate-limiting/README.md)
