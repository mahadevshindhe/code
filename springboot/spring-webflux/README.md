# Reactive Commerce Platform

A Spring Boot WebFlux reference architecture: an order-to-shipment commerce backend, built to
be read, run, broken and learned from. It is reactive from the HTTP edge through the database
drivers, and it uses Kafka to run an order saga across inventory, payment and shipping.

Every behaviour described here is pinned by a test. Every known limit is written down in
[the blueprint's risk table](docs/architecture/ARCHITECTURE_BLUEPRINT.md#9-risks-and-open-issues).

| Read next | For |
|---|---|
| [Architecture blueprint](docs/architecture/ARCHITECTURE_BLUEPRINT.md) | Decisions (ADRs), component inventory, risks |
| [Architecture diagrams](docs/architecture/DIAGRAMS.md) | 13 Mermaid views with architect notes |
| [WebFlux complete guide](docs/webflux-concepts/SPRING_WEBFLUX_COMPLETE_GUIDE.md) | Every concept used, explained with this code |
| [Module guide](docs/modules/MODULE_GUIDE.md) | Per-module flows, APIs, tests, interview questions |
| [Deployment](docs/operations/DEPLOYMENT.md) | Configuration, secrets, production checklist |
| [Troubleshooting](docs/operations/TROUBLESHOOTING.md) | Symptom, cause, fix: the real problems this project hit |

## Project overview

Customers sign up, browse a catalogue, and place orders. An order is accepted immediately (HTTP
202), then a saga reserves stock, authorizes payment and books a carrier, compensating in
reverse if any step fails. Customers follow progress over Server-Sent Events. Prices stream
over SSE and WebSocket.

| Capability | Highlights |
|---|---|
| Auth | Built-in RS256 JWT issuer, signup, login rate limiting, roles `ADMIN` / `CUSTOMER`, object-level access checks |
| Customer | CRUD with optimistic locking, NDJSON export |
| Catalog | Functional routes, Redis cache-aside, partner feed import with bounded concurrency, live prices (SSE + WebSocket), reviews in MongoDB |
| Inventory | Atomic conditional SQL (no overselling), idempotent reservations, warehouse sync over WebClient |
| Order | Idempotency keys, keyset (cursor) paging, orchestrated saga |
| Payment | Circuit breaker, bulkhead, retries made safe by idempotency keys |
| Shipment | Scatter-gather carrier quotes within a time budget, booking |
| Notification | Kafka-driven, MongoDB change streams pushed over SSE, per customer |

## Technology stack

| Area | Choice |
|---|---|
| Language / build | Java 26 (final features only), Maven 3.9 via the wrapper |
| Framework | Spring Boot 4.2 (Spring Framework 7.1), WebFlux on Netty, Project Reactor 2026.0 |
| Data | PostgreSQL 18 with R2DBC and Flyway; MongoDB 8 (reactive driver, replica set); Redis 8 (Lettuce) |
| Messaging | Apache Kafka 4.4 (KRaft) with spring-kafka 4.2; transactional outbox |
| Security | Spring Security 7.2 reactive resource server, Nimbus JOSE (RS256) |
| HTTP clients | WebClient with per-partner pools; Resilience4j circuit breaker and bulkhead |
| Observability | Micrometer (metrics, Observation, tracing), OpenTelemetry OTLP, Grafana LGTM, ECS JSON logs |
| API docs | springdoc-openapi (Swagger UI in dev) |
| Tests | JUnit 5, Mockito, Reactor Test, WebTestClient, Testcontainers 2, BlockHound, JaCoCo, k6 |

## Architecture overview

One deployable modular monolith (ADR-001). Packages are organized by bounded context, and each
context is hexagonal inside: `api` → `application` (services and ports) → `domain`, with
adapters in `infrastructure`. Cross-cutting code lives in `platform`, and shared value types in
`shared`.

```
src/main/java/com/example/reactivecommerce/
├── auth/  customer/  catalog/  inventory/  order/  payment/  shipment/  notification/
├── platform/   error, security, messaging (outbox, relay, listeners), client (WebClient),
│               observability, persistence, ratelimit, web (correlation id), config
├── shared/     Money, sealed CommerceMessage hierarchy, Topics, paging
├── simulator/  partner APIs (warehouse, carriers, payment, catalog feed) for dev and tests
└── lab/        Reactor operator demos behind /lab (ADMIN)
```

See [the diagrams](docs/architecture/DIAGRAMS.md) for the request flow, threading, saga, outbox
and deployment views.

## Prerequisites

| Tool | Version | Used for |
|---|---|---|
| JDK | 26 (Temurin 26.0.1 or later) | Build and run |
| Docker | Docker Desktop or Engine with Compose v2 | Dev infrastructure, Testcontainers, the container image |
| RAM | 8 GB free recommended | The full stack (app, Kafka, Postgres, Mongo, Redis, Grafana) |
| Optional | `openssl` | Generating JWT keys for the `prod` profile |

## Java 26 setup

```bash
java -version          # must report 26
# Windows (PowerShell):  $env:JAVA_HOME = "C:\path\to\jdk-26"
# macOS / Linux:         export JAVA_HOME=/path/to/jdk-26
```

No preview features are used, so no `--enable-preview` is needed (ADR-013). The tests run with
`-XX:+AllowRedefinitionToAddDeleteMethods -XX:+EnableDynamicAgentLoading` for BlockHound. The
POM sets these, and the JVM prints a deprecation warning for the first flag.

## Maven setup

Use the wrapper; it downloads the pinned Maven version:

```bash
./mvnw -v                 # Windows: mvnw.cmd -v
./mvnw verify             # compile, unit + lab tests, integration tests, coverage report
```

`mvnw` must keep LF line endings (`.gitattributes` enforces it); with CRLF the Linux image build
fails.

## Application startup

The `dev` profile starts the infrastructure from `compose.yaml` automatically, through Spring
Boot's Docker Compose support, and derives the connection details from it.

```bash
cp .env.example .env      # once; set POSTGRES_USER / POSTGRES_PASSWORD
AUTH_BOOTSTRAP_ADMIN_USERNAME=admin@example.com \
AUTH_BOOTSTRAP_ADMIN_PASSWORD='choose-a-long-password' \
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

| URL | What |
|---|---|
| http://localhost:8080/swagger-ui.html | API explorer (dev only) |
| http://localhost:8080/actuator/health | Health (public) |
| http://localhost:3000 | Grafana: dashboard "Reactive Commerce Platform", Tempo traces, Loki logs |
| http://localhost:8089 | Partner simulator (in-process) |

In `dev` the JWT key pair is ephemeral (tokens die with the process), the partner simulator runs
inside the app, and every request is traced.

## Docker startup

Run the whole stack, including the app as a container with the `prod` profile:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt.key
openssl rsa -in jwt.key -pubout -out jwt.pub
echo "AUTH_JWT_PRIVATE_KEY_LOCATION=base64:$(base64 -w0 jwt.key)" >> .env
echo "AUTH_JWT_PUBLIC_KEY_LOCATION=base64:$(base64 -w0 jwt.pub)" >> .env
echo "AUTH_BOOTSTRAP_ADMIN_USERNAME=admin@example.com" >> .env
echo "AUTH_BOOTSTRAP_ADMIN_PASSWORD=choose-a-long-password" >> .env
rm jwt.key jwt.pub

docker compose --profile app up --build -d
docker compose --profile app ps          # all services healthy
docker compose --profile app stop        # graceful; keeps data volumes
```

The image is multi-stage, JRE 26 on Alpine, non-root, layered (dependencies change rarely).
Kafka has two listeners: `localhost:9092` for the host and `kafka:29092` for containers.

## Database configuration

| Store | Schema / setup | Connection (prod) |
|---|---|---|
| PostgreSQL | Flyway migrations `src/main/resources/db/migration/V1..V5` run at startup over JDBC | `SPRING_R2DBC_URL`, `SPRING_R2DBC_USERNAME`, `SPRING_R2DBC_PASSWORD`, `SPRING_FLYWAY_URL`, `SPRING_FLYWAY_USER`, `SPRING_FLYWAY_PASSWORD` |
| MongoDB | Must be a replica set (change streams); indexes created at startup | `SPRING_MONGODB_URI` |
| Redis | No schema; keys `product:*`, `ratelimit:*` with TTLs | `SPRING_DATA_REDIS_URL` |
| Kafka | Topics and `.DLT` topics created at startup (`messaging.topics.partitions`, `.replicas`) | `SPRING_KAFKA_BOOTSTRAP_SERVERS` |

The R2DBC pool holds 20 connections and fails an acquire after 3 s rather than queueing
forever. In `dev` and in tests, all connection details come from Compose or Testcontainers, so
no URLs appear in the YAML files.

## API endpoint documentation

All endpoints are under `/api/v1`. Errors are always `application/problem+json` (RFC 9457) with
`errorCode` and `correlationId`. Swagger UI is available in `dev`.

| Method and path | Role | Notes |
|---|---|---|
| `POST /auth/signup` | public | Creates a customer and account, returns a token |
| `POST /auth/token` | public | Login; 5 attempts per user per minute, then 429 with `Retry-After` |
| `GET /auth/me` | any | Token claims as the server sees them |
| `GET /products?category=&page=&size=&sort=`, `GET /products/{id}` | public | Offset paging with an allow-listed sort; single-product reads are cached in Redis |
| `GET /products/price-changes` | public | SSE stream of price changes |
| `WS /ws/prices` | public | Send `{"productIds":[...]}`; receive matching price changes |
| `POST /products`, `PUT /products/{id}/price`, `DELETE /products/{id}`, `POST /products/import` | ADMIN | Optimistic locking on price changes |
| `POST /products/{id}/reviews` | CUSTOMER | Reviews are stored in MongoDB |
| `GET /products/{id}/reviews`, `GET /products/{id}/rating`, `GET /reviews/live` | public | Rating aggregation; live reviews over SSE |
| `POST /orders` | CUSTOMER | Requires the `Idempotency-Key` header; returns 202 with `Location` |
| `GET /orders/{id}`, `GET /orders?cursor=&limit=` | CUSTOMER (own orders) | Another customer's order returns 404 |
| `GET /notifications`, `GET /notifications/live` | CUSTOMER | Live stream over SSE |
| `GET /customers/{id}`, `PUT /customers/{id}` | owner or ADMIN | Optimistic locking (`version`) |
| `POST /customers`, `GET /customers`, `DELETE /customers/{id}`, `GET /customers/export` (NDJSON) | ADMIN | |
| `GET /inventory/{productId}`, `POST /inventory/{productId}/restock`, `PUT /inventory/{productId}/sync`, `GET /inventory/low-stock`, `/inventory/reservations...` | ADMIN | |
| `GET /shipping/quotes?weightGrams=` | any | Scatter-gather across carriers, 800 ms budget |

Place an order:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/signup -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","fullName":"Me","password":"a long enough password"}' | jq -r .token.accessToken)
curl -i -X POST localhost:8080/api/v1/orders -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $(uuidgen)" \
  -d '{"lines":[{"productId":"<id>","quantity":1}]}'
curl -N localhost:8080/api/v1/notifications/live -H "Authorization: Bearer $TOKEN"
```

## Authentication instructions

1. Get a token with `POST /api/v1/auth/signup` (new customer) or `POST /api/v1/auth/token`
   (`{"username","password"}`). Tokens are RS256 JWTs and last 15 minutes.
2. Send it as `Authorization: Bearer <token>`.
3. The first admin comes from `AUTH_BOOTSTRAP_ADMIN_USERNAME` / `AUTH_BOOTSTRAP_ADMIN_PASSWORD`. It
   is created on first start only, so remove the variables afterwards.
4. Claims: `sub` (user id), `roles`, `customer_id`, `preferred_username`, `iss=reactive-commerce`.

`/actuator/prometheus` and `/lab/**` require `ADMIN`. Health and info are public.

## Testing instructions

```bash
./mvnw test                          # unit + lab tests (no Docker needed)
./mvnw verify                        # + integration tests with Testcontainers (Docker needed)
./mvnw verify -Dit.test=OrderFlowIT  # one integration test class
./mvnw verify -Djacoco.skip=true     # skip coverage
```

| Suite | What it covers |
|---|---|
| Unit (`*Test`) | Domain rules, saga decisions, services with mocks, web slices, resilience scenarios against the simulator |
| Lab (`lab/**`) | Reactor behaviour: operators, backpressure, schedulers, Sinks, Context vs ThreadLocal vs ScopedValue, BlockHound |
| Integration (`*IT`) | The real app against Postgres, Mongo, Redis and Kafka containers; BlockHound active for the whole JVM |

The coverage report is written to `target/site/jacoco/index.html`.

For a load test against a running stack, see `load/k6/commerce-load.js`. Run it twice and read
the second result, because the first run on a fresh JVM also measures JIT warm-up.

## Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `docker compose up` fails: `set POSTGRES_USER in .env` | No `.env` | `cp .env.example .env` |
| App does not start: `auth.jwt.private-key-location ...` | `prod` profile without keys | Set the two `AUTH_JWT_*` variables (see Docker startup) |
| Mongo change streams fail | Mongo is not a replica set | Use the compose service (`--replSet rs0`) or `MongoDBContainer.withReplicaSet()` |
| App in a container cannot reach Kafka | It used `localhost:9092` | Use `kafka:29092` (the internal listener) |
| `BlockingOperationError` in a test | A blocking call on an event loop | See [Troubleshooting](docs/operations/TROUBLESHOOTING.md#blockhound) |
| Integration tests time out on first request | Cold JVM plus container start on a loaded machine | Re-run; ITs share one context and its containers |

More cases, including every bug this project hit, are in
[docs/operations/TROUBLESHOOTING.md](docs/operations/TROUBLESHOOTING.md).

## Production deployment considerations

- **Secrets come from the environment** (JWT keys, database credentials), and nothing is baked
  into the image. Rotating the JWT key invalidates existing tokens.
- **Scale out freely**: instances are stateless. Kafka partitions (3 by default) cap the consumers
  per group, so raise `messaging.topics.partitions` before scaling past that, and set
  `messaging.topics.replicas=3`.
- **Behind a proxy, set `server.forward-headers-strategy`**, or the per-IP login limit sees the
  proxy's address for every user.
- **Probes**: liveness is `/actuator/health/liveness` (no dependencies) and readiness is
  `/actuator/health/readiness` (Postgres, Mongo, Redis).
- **Alert on `commerce.outbox.oldest.age`**, circuit-breaker state, R2DBC pending connections and
  HTTP 5xx; the Grafana dashboard shows all of them.
- **Graceful shutdown** drains for 20 s per phase; give the orchestrator a longer grace period.
- **Swagger is off in `prod`**. Create MongoDB indexes in a migration step, not at startup, for
  large collections.

See [docs/operations/DEPLOYMENT.md](docs/operations/DEPLOYMENT.md) for the full checklist.
