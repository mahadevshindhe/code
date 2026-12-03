# Reactive Commerce Platform — Architecture Blueprint (Stage 1)

Status: **APPROVED** 2026-12-02. ADR-001 (modular monolith), ADR-003 (spring-kafka bridged) and ADR-004 (built-in JWT issuer) confirmed by the owner.
Date: 2026-12-02

---

## 1. Repository inspection

| Finding | Consequence |
|---|---|
| `springboot/spring-webflux/` is empty; git root is `code/` | Greenfield project. This folder becomes the project root (`artifactId=reactive-commerce-platform`). Nothing gets overwritten. |
| Sibling projects use Boot 4.1.0 / 3.5.16; `testing-web` already uses Java 26 | Java 26 + Boot 4.x already works on this machine. |
| Root `.gitignore` ignores `target/` only for specific docker-tutorial paths | Add a project-local `.gitignore` for `target/`. |
| JDK 26.0.1 (Oracle HotSpot), Maven 3.9.6 installed | Maven wrapper pins Maven 3.9.x. `.mvn/jvm.config` adds `--enable-native-access=ALL-UNNAMED` to silence the Jansi warning on JDK 26. |
| Docker CLI and Compose v5.1.3 installed, **daemon not running** | Testcontainers ITs and `docker compose up` **cannot be verified** until Docker Desktop is started. Unit and web-slice tests run without Docker. |

## 2. Verified technology baseline

Versions come from Maven Central metadata on 2026-12-02. Everything else is managed by the Boot BOM.

| Concern | Choice | Version | Verification / note |
|---|---|---|---|
| Language | Java | 26 (final features only, no `--enable-preview`) | `java -version` → 26.0.1 |
| Platform | Spring Boot | **4.2.0** (released 2026-11-19) | Latest on Central. Brings Framework 7.1.0, Reactor 2026.0.0, Netty 4.2.20 |
| Web | spring-boot-starter-webflux (Reactor Netty) | BOM | |
| SQL | spring-boot-starter-data-r2dbc + r2dbc-postgresql | 1.1.3 | Flyway 12.11 runs migrations over **JDBC** (it has no R2DBC driver), at startup only |
| NoSQL | spring-boot-starter-data-mongodb-reactive | driver 5.13 | Change streams need a replica set (single-node `rs0` in Compose) |
| Cache | spring-boot-starter-data-redis-reactive (Lettuce) | 7.8 | |
| Messaging | spring-boot-starter-kafka (spring-kafka) | 4.2.0 / clients 4.4.0 | See ADR-003: **the reactive template no longer exists** |
| Security | spring-boot-starter-security + oauth2-resource-server | BOM | |
| API docs | springdoc-openapi-starter-webflux-ui | **3.2.1** | Its parent POM is Boot 4.2.0 |
| Resilience | resilience4j-spring-boot4 + resilience4j-reactor | **2.4.0** | Compiled against Boot 4.0.0; works on 4.2 if the build passes (checked in Stage 2) |
| Observability | spring-boot-starter-opentelemetry, micrometer-registry-prometheus | Micrometer 1.18, OTel 1.68 | Boot 4 has a native OTel starter |
| Tests | spring-boot-starter-webflux-test, reactor-test, Testcontainers | 2.0.5 | Testcontainers 2.x module names (`testcontainers-postgresql`, …) |
| Blocking detection | BlockHound | 1.0.19 | **Risk:** JDK 26 support unproven. Spike in Stage 2 (ADR-009) |

**Deliberately not added:** Lombok, MapStruct (records with hand-written mappers are enough), Spring Cloud Gateway (ADR-007), WireMock (the in-app partner simulator covers it), Gatling (a k6 script is provided instead), Spring Modulith (package rules are enforced by convention).

## 3. Architectural style

**A modular monolith built as one deployable, organised package-by-bounded-context, with hexagonal layering inside each context.**

The brief says not to add microservices just to show technology. Eight bounded contexts in one deployable demonstrate every WebFlux concept without the overhead of eight repositories, pipelines and databases. Contexts talk to each other **only** through:

1. **Kafka domain events**, for the asynchronous saga, and
2. **Application-layer ports** (Java interfaces), for synchronous queries such as "get product price".

This means any context can later move out into its own service: the port becomes a WebClient adapter, and the events are already on Kafka.

Real **WebClient** traffic goes to *external partner systems* (payment gateway, carrier, external product catalog, warehouse WMS). A **partner simulator** stands in for them: a set of functional routes under `/simulator/**` with configurable latency and failure injection. WebClient reaches it over real HTTP on the loopback interface. Its base URLs are configurable, so in production they point at real partners.

```mermaid
flowchart LR
  subgraph Clients
    UI[Web / Mobile]
    OPS[Ops console - SSE / WebSocket]
  end
  subgraph App["reactive-commerce-platform (Reactor Netty)"]
    direction TB
    SEC[Security WebFilterChain<br/>JWT, correlation-id, rate limit]
    subgraph Contexts
      CUS[customer]
      CAT[catalog]
      INV[inventory]
      ORD[order + saga orchestrator]
      PAY[payment]
      SHP[shipment]
      NOT[notification]
    end
    OUT[Outbox relay]
    SIM[/simulator/** partner stubs/]
    LAB[lab: Reactor concepts]
  end
  PG[(PostgreSQL<br/>R2DBC)]
  MG[(MongoDB rs0)]
  RD[(Redis)]
  KF[[Kafka KRaft]]
  OTEL[Grafana LGTM<br/>OTLP + Prometheus]

  UI --> SEC --> Contexts
  OPS --> SEC
  CUS & CAT & INV & ORD & PAY & SHP --> PG
  NOT --> MG
  CAT -- cache-aside --> RD
  ORD & INV & PAY & SHP -- write in same tx --> PG
  OUT -- poll outbox --> PG
  OUT -- publish --> KF
  KF -- consume --> ORD & INV & PAY & SHP & NOT
  PAY & SHP & CAT & INV -- WebClient + Resilience4j --> SIM
  App -- traces/metrics/logs --> OTEL
```

## 4. Component inventory

| Context | Store | Inbound adapters | Outbound adapters | Concepts it showcases |
|---|---|---|---|---|
| **customer** | PG | Annotated `@RestController` | R2DBC repository | Validation, ResponseEntity, pagination, ProblemDetail errors, password hashing |
| **catalog** (product) | PG + Redis + Mongo (read model) | **Functional** `RouterFunction` + handlers | R2DBC, `ReactiveRedisTemplate`, `ReactiveMongoTemplate`, WebClient (external catalog import) | Cache-aside, TTL, invalidation, CQRS read model, aggregation, large/streaming import (`bodyToFlux` + `limitRate`) |
| **inventory** | PG | Annotated + Kafka listener | `R2dbcEntityTemplate`, custom repo, WebClient (WMS sync) | Optimistic locking (`@Version`), conditional `UPDATE … WHERE qty >= ?`, transactions |
| **order** | PG | Annotated, SSE status stream | R2DBC, outbox, saga state | `TransactionalOperator`, outbox, **orchestrated saga**, idempotency key, cursor pagination |
| **payment** | PG | Kafka listener | WebClient → payment gateway | Circuit breaker, retry, time limiter, bulkhead, fallback, JWT propagation, idempotent consumer |
| **shipment** | PG | Kafka listener, annotated | WebClient → carrier | Concurrent calls (`Mono.zip` of rate quotes), `timeout`, degraded mode |
| **notification** | Mongo | Kafka listener (**choreography**), WebSocket, SSE | `ReactiveMongoRepository`, change streams | Hot publisher with `Sinks.many().multicast()`, change stream → WebSocket push |
| **auth** | PG (customers) | `/auth/token` | `ReactiveUserDetailsService`, `NimbusJwtEncoder` | ADR-004 |
| **lab** | — | `/lab/**` (functional + annotated) | — | Operator catalogue, flatMap/concatMap/flatMapSequential/switchMap comparison, schedulers, Context, backpressure, hot/cold, `cache()`/`share()`/`replay()`, cancellation, BlockHound demo. Most of it is **executable as StepVerifier tests** |

Cross-cutting (`platform` package): security, error model, correlation-id `WebFilter`, observability, WebClient factory, Resilience4j wiring, outbox relay, Kafka config, OpenAPI config.

## 5. Package structure (deviation from the brief, on purpose)

The brief suggests package-by-layer (`controller/`, `service/`, `repository/` …). At eight contexts, that puts every context's classes side by side and hides the boundaries. I propose **package-by-context with hexagonal layers inside**. All the brief's layer names still exist, one level down:

```
com.example.reactivecommerce
├── ReactiveCommerceApplication.java
├── platform/                       # cross-cutting, no business logic
│   ├── config/  security/  error/  observability/  web/ (correlation filter)
│   ├── client/  (WebClient factory, filters)   resilience/
│   ├── messaging/ (Kafka config, outbox relay, idempotent-consumer support)
│   └── cache/
├── shared/                         # shared kernel: Money, ids, DomainEvent, Page/Cursor
├── order/
│   ├── domain/        # records, sealed OrderStatus, invariants; no Spring imports
│   ├── application/   # use cases (services), ports (interfaces), saga orchestrator
│   ├── infrastructure/# persistence/ (entities, repos), messaging/, client/
│   └── api/           # controller/ or router/+handler/, dto/, mapper/
├── customer/ catalog/ inventory/ payment/ shipment/ notification/ auth/  (same shape)
├── simulator/                      # partner stubs (functional routes), profile-gated
└── lab/                            # learning-only Reactor demos, clearly separated
```

Rule: `domain` imports nothing from Spring. `api` never returns entities. A context reaches into another context only through that context's `application` port or its events.

## 6. Key flows

### 6.1 Place order: orchestrated saga plus choreography

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant O as order API
  participant DB as PostgreSQL
  participant R as Outbox relay
  participant K as Kafka
  participant S as OrderSaga (orchestrator)
  participant I as inventory
  participant P as payment
  participant G as Payment gateway (WebClient)
  participant SH as shipment
  participant N as notification
  C->>O: POST /api/v1/orders (Idempotency-Key)
  O->>DB: tx{ insert order PENDING, saga STARTED, outbox OrderPlaced }
  O-->>C: 202 Accepted + Location
  R->>DB: poll outbox (FOR UPDATE SKIP LOCKED)
  R->>K: OrderPlaced (key=orderId)
  K->>S: OrderPlaced
  S->>K: ReserveInventory command
  K->>I: ReserveInventory
  I->>DB: tx{ conditional decrement, outbox InventoryReserved }
  K->>S: InventoryReserved
  S->>K: AuthorizePayment
  K->>P: AuthorizePayment
  P->>G: POST /payments (CB + retry + timeout)
  alt authorized
    P->>K: PaymentAuthorized
    S->>K: CreateShipment
    K->>SH: CreateShipment
    SH->>K: ShipmentCreated
    S->>DB: order CONFIRMED
  else declined / CB open
    P->>K: PaymentFailed
    S->>K: ReleaseInventory (compensation)
    S->>DB: order CANCELLED
  end
  K-->>N: every Order*/Payment*/Shipment* event (choreography)
  N-->>C: SSE / WebSocket push
```

Consistency model: **no distributed transaction.** Each step is a local R2DBC transaction plus an outbox row (atomic). Delivery is at-least-once. Consumers are idempotent through a `processed_events(event_id)` table written in the same transaction as their effect. Kafka keys are the `orderId`, which gives per-order ordering. Failed messages get bounded retries, then go to a `<topic>.DLT`.

### 6.2 Read product (cache-aside)
`GET /api/v1/products/{id}` → Redis `GET` → on a miss, R2DBC → Redis `SET` with TTL → response. The write path does DB commit → `DEL` key, plus a `ProductChanged` event that evicts entries on other instances.

## 7. Architecture Decision Records (summary)

| # | Decision | Alternatives rejected | Trade-off accepted |
|---|---|---|---|
| ADR-001 | Single deployable modular monolith | Microservice per context; multi-module Maven per context | Not independently deployable, but splitting is mechanical because the boundaries are ports and events |
| ADR-002 | PostgreSQL/R2DBC for transactional data; MongoDB for notifications, the catalog read model and the audit timeline; Redis for cache and idempotency keys | Mongo for everything; PG for everything | Three stores to operate. Each is used where its strengths are real, not decorative |
| **ADR-003** | **Kafka via spring-kafka 4.2: `KafkaTemplate` (CompletableFuture → `Mono.fromFuture`) and `@KafkaListener` methods returning `Mono<Void>` (async ack). Only the outbox relay touches the producer, never request threads.** | `reactor-kafka` 1.3.25: discontinued (spring.io, May 2025), not in Boot's BOM, built against kafka-clients 3.9.1 while Boot 4.2 manages 4.4.0. `ReactiveKafkaProducerTemplate` is **gone** from spring-kafka 4.2.0 (checked in the jar) | The Kafka *client* is not Reactive Streams end-to-end (consumer threads are container threads). Back-pressure toward Kafka comes from the listener's concurrency and `max.poll.records`, not from `request(n)`. This is documented honestly in the guide; `reactor-kafka` is shown as a historical comparison only |
| ADR-004 | The app issues RS256 JWTs itself (`/auth/token`: `ReactiveUserDetailsService` → `ReactiveAuthenticationManager` → `NimbusJwtEncoder`) and validates them as an OAuth2 Resource Server. The signing key comes from env/keystore, or an **ephemeral key is generated** in `dev` | Keycloak in Compose (realistic but heavy, ~1 GB, slow start) | Not a real IdP. Production switches to `issuer-uri` with config only, and the resource-server code is unchanged |
| ADR-005 | Orchestrated saga for order fulfilment; choreography for side effects (notifications, read models, cache eviction) | Pure choreography; pure orchestration | Shows both styles, each where it fits best |
| ADR-006 | Transactional outbox with a polling relay (`SELECT … FOR UPDATE SKIP LOCKED`, reactive loop on a dedicated scheduler) | Debezium CDC | Latency is roughly the poll interval. No Kafka Connect cluster to run |
| ADR-007 | No separate API gateway service. Edge concerns (JWT, rate limit, correlation-id, CORS) run as `WebFilter`s; Spring Cloud Gateway placement appears in the deployment diagram | Spring Cloud Gateway module | Gateway *pattern* is documented but not deployed |
| ADR-008 | Errors use RFC 9457 `ProblemDetail` plus `errorCode`, `correlationId` and `traceId` extensions. **One** `WebExceptionHandler` (order -2) handles annotated controllers, functional routes and filters alike, using a pattern-matching `switch` over a sealed `ApplicationException` hierarchy (*revised in Stage 2: a `@RestControllerAdvice` would only cover annotated controllers*) | Custom error envelope; advice plus a separate handler | Standard format, so clients and gateways already understand it. Security entry points reuse it in Stage 5 |
| ADR-009 | BlockHound only in tests (`-XX:+AllowRedefinitionToAddDeleteMethods -XX:+EnableDynamicAgentLoading`). **Stage 2 spike: works on JDK 26.0.1.** The JVM warns that the flag is deprecated and may be removed, so re-check on every JDK upgrade | Running BlockHound in prod | Detection is test-time only |
| ADR-010 | Observability: Boot OTel starter → OTLP → `grafana/otel-lgtm` (Tempo, Loki, Prometheus, Grafana in one container); `/actuator/prometheus` also exposed; `spring.reactor.context-propagation=auto`; Boot-native structured logging (ECS JSON) | Separate Prometheus, Grafana, Jaeger and Loki containers | One container for local use. Production docs show the split topology |
| ADR-011 | Virtual threads are **not** turned on for the Netty event loop. `reactor.schedulers.defaultBoundedElasticOnVirtualThreads=true` is shown as an opt-in for blocking isolation | Turning on `spring.threads.virtual.enabled` everywhere | Covered in the guide: VTs and WebFlux solve the same problem differently, and mixing them blurs the threading model |
| ADR-012 | Annotated controllers for CRUD-style resources (customer, order, inventory, shipment); functional routes for catalog, simulator and lab | One style throughout | Two styles to learn; a comparison table is in the guide |
| ADR-013 | Java 26 *final* features only: records, sealed interfaces plus pattern-matching `switch` (saga state machine, event hierarchy), record patterns, unnamed variables `_`, `ScopedValue` (contrasted with Reactor Context), flexible constructor bodies (validation in record canonical constructors) | Preview features (e.g. primitive patterns) | No `--enable-preview` in the build |

## 8. Implementation milestones

Each milestone ends with a gate: `./mvnw verify` green (ITs need Docker), plus a short report covering what was verified and what was not.

| Stage | Scope | Exit gate |
|---|---|---|
| 2 Foundation | pom (Boot 4.2.0, Java 26), wrapper, `.gitignore`, package skeleton, `application*.yml`, Actuator health/readiness/liveness, error model, correlation filter, Compose file (PG, Mongo rs0, Redis, Kafka KRaft, otel-lgtm). **Spikes:** resilience4j-spring-boot4 on Boot 4.2, BlockHound on JDK 26 | App starts with `dev` profile; `/actuator/health` UP; spike results recorded |
| 3 WebFlux fundamentals | `lab` operator catalogue and StepVerifier tests, the four-operator comparison, annotated customer API, functional catalog routes, SSE/NDJSON streaming, validation, pagination | Unit and web-slice tests green |
| 4 Data and HTTP | Flyway schema; R2DBC repos, `R2dbcEntityTemplate`, custom repo, `TransactionalOperator`; Mongo repo, template, aggregation, change stream; WebClient factory and filters plus simulator; Redis cache-aside | Testcontainers ITs green (**Docker required**) |
| 5 Security | Filter chain, JWT issue/validate, roles ADMIN/CUSTOMER/OPERATIONS, `@PreAuthorize`, custom `ReactiveAuthorizationManager` (customer may only read own orders), CORS, CSRF rationale | Security tests green (`mockJwt()`, 401/403 matrix) |
| 6 Messaging | Outbox relay, topics and DLTs, idempotent consumers, saga orchestrator and compensation, notification choreography | End-to-end order IT: placed → confirmed, and placed → cancelled |
| 7 Advanced | Schedulers, Context vs ThreadLocal vs ScopedValue, Sinks, hot/cold, WebSocket, Resilience4j operators with failure-injection scenarios, cancellation and cleanup | Tests green, including resilience scenario tests |
| 8 Production readiness | Observability (custom metrics, Reactor `tap(Micrometer.observation)`), Grafana dashboard JSON, Dockerfile (layered, non-root, JRE 26), graceful shutdown, prod profile | `docker compose up` brings the stack up healthy (**Docker required**) |
| 9 Testing and validation | Fill coverage gaps, concurrency and backpressure tests, k6 script, full `./mvnw verify` | Green build, results reported verbatim |
| 10 Documentation | README, `SPRING_WEBFLUX_COMPLETE_GUIDE.md`, all 13 Mermaid diagrams, deployment and troubleshooting docs, interview questions per module | Docs cross-checked against code |

## 9. Risks and open issues

| Risk | Likelihood | Mitigation |
|---|---|---|
| ~~Docker daemon not running~~ | Resolved | Docker 29.4.3 running; ITs and compose verified in Stage 2 |
| ~~BlockHound rejects JDK 26~~ | Resolved | Spike passed on 26.0.1 (`BlockHoundTest`). Remaining risk: the deprecated JVM flag gets removed in a future JDK |
| ~~resilience4j-spring-boot4 2.4.0 incompatible with Boot 4.2~~ | Resolved | Autoconfig binds YAML on 4.2.0 (`ApplicationIT.resilience4jBindsConfigurationOnSpringBoot42`) |
| Scope is very large for one repo, and the docs could drift from the code | High | Concepts are demonstrated as tests; docs link to real files; the Stage 10 cross-check is a gate |
| Kafka in one JVM looks artificial ("why not a method call?") | — | Explicit in ADR-001/003: the events are the split seam, and the guide says when an in-process call is the better choice |
| Functional routes are invisible to springdoc without explicit metadata | Known (Stage 3) | Catalog routes are not in `/v3/api-docs` yet. Add `@RouterOperation` metadata or document them in the README; listed as a trade-off in the annotated-vs-functional comparison |
| Tests that mutate global Reactor state (virtual time, BlockHound) interfere with other tests in the same JVM | Found in Stage 3 | Lab tests run in a separate surefire execution (own JVM); see `pom.xml`. Hung requests never reached application code (verified with `log()` probes) |
| Mongo change streams need a replica set | Resolved (Stage 4) | `--replSet rs0` plus an init healthcheck in Compose. Testcontainers 2.x `MongoDBContainer` is **not** a replica set by default: it needs `.withReplicaSet()` (found when the change-stream IT failed with error 40573) |
| MongoDB driver 5 has no default UUID representation | Resolved (Stage 4) | `spring.mongodb.representation.uuid=standard`; without it, saving a document with a `UUID` fails with `CodecConfigurationException` |
| Store timestamp precision differs (Postgres µs, BSON ms) | Resolved (Stages 3 and 4) | Clock ticks in µs; Mongo-bound timestamps are truncated to ms in the domain factory. ITs assert that the POST response equals the stored value |
| Cache eviction can be lost (Redis error after a DB write) | Accepted | Entry stays stale until its 10-minute TTL. Upgrade path: publish an invalidation event (Stage 6 Kafka) |
| JWTs cannot be revoked before expiry; no refresh tokens | Accepted (Stage 5) | Access tokens live 15 min. Disabling an account stops new logins, not tokens already issued. Upgrade: refresh tokens plus a deny-list keyed by `jti` in Redis, or a real authorization server |
| Single signing key, no rotation, no JWKS endpoint | Accepted (Stage 5) | Key ID is the RFC 7638 thumbprint, so adding a second key for rotation does not break the header format. Publish `/.well-known/jwks.json` when another service has to verify tokens |
| Login has no brute-force protection | Open, Stage 7 | Add a Resilience4j `RateLimiter` per username and per IP on `POST /auth/token` |
| Signup reveals whether an email is registered (409) | Accepted | Trade-off for a clear UX; the login endpoint itself does not leak it (same error, one hash per attempt) |
| Prometheus scrape now requires ADMIN | Open, Stage 8 | Production: move actuator to a separate management port reachable only from the cluster network, and permit it there |
| `KafkaProducer.send()` can block its caller; the future completes on the producer's I/O thread | **Found and fixed (Stage 6)** | The relay chained the next `send()` on the producer I/O thread, and the send waited for topic metadata that only that thread fetches: a self-deadlock of `max.block.ms` (60 s). Fix: `subscribeOn(boundedElastic)` for the send, `publishOn(parallel)` after it, and `max.block.ms=5000`. Lesson: "returns a future" does not mean "non-blocking" |
| Relay ordering across instances | Accepted | One relay instance sends a key's messages in order. With several instances, `SKIP LOCKED` can split one order's rows across batches. The saga tolerates this, because events that do not fit the current step are ignored. Strict ordering would need per-key locking or CDC (ADR-006) |
| Published outbox rows are never deleted | **Done (Stage 8)** | `OutboxMaintenance` deletes published rows older than `messaging.outbox.retention` (7d) in batches of 1000, and keeps the `commerce.outbox.pending` / `commerce.outbox.oldest.age` gauges current. Alert on the age, not the count |
| Confirmed orders keep their stock in `reserved` | Accepted | Stock is never oversold, but `on_hand` is not decremented at dispatch. Add a CommitReservation step when the warehouse ships |
| Payment provider unavailable cancels the order | Accepted (shortcut) | Simple and safe (no money taken). A real shop would park the order and retry authorization later |
| Async (`Mono`) listeners process records of different partitions concurrently | Known | Each handler holds an R2DBC connection only inside its short transaction. External calls happen before the transaction, so the pool (20) is not held while waiting on partners |
| Login brute force | **Mitigated (Stage 7)** | Redis fixed-window limits, checked before bcrypt: 5 attempts per username and 100 per client address per minute. Over the limit: 429 with `Retry-After`. Fails **open** if Redis is down (logged), so a Redis outage cannot become a login outage. Behind a proxy, `server.forward-headers-strategy` must be set or every user shares the proxy's address |
| Fixed window allows a burst at the window edge | Accepted | Up to 2x the limit across a window boundary. A sliding window or token bucket would fix it; not worth the complexity for login |
| BlockHound in integration tests | **On (Stage 7)** | Installed for the whole IT JVM, with an ApplicationIT canary. Two library one-time inits are allow-listed (Hibernate Validator bundle load; Prometheus exemplar tracer lookup). Pitfall found: `BlockHound.builder().install()` skips the Reactor integration and silently checks nothing; use `BlockHound.install(...)` |
| Bulkhead rejections must not open the circuit | Done | `ignore-exceptions: BulkheadFullException`. Our own overload is not evidence that the provider is failing |
| WebSocket feed is unauthenticated | Accepted | Public price data. A private feed needs a token in the first message plus an Origin check (cross-site WebSocket hijacking) |
| Distributed tracing broke at the outbox | **Found and fixed (Stage 8)** | Tempo showed one trace per saga hop: the relay's poll loop has no parent span. Each outbox row now stores the W3C `traceparent` of the transaction that wrote it (V5), read from the Reactor Context. Kafka listeners put their observation into that Context, and the relay resumes the stored parent around `send()`. Verified: one order = one trace from `POST /orders` through every hop (IT plus Tempo) |
| Metrics reach Grafana by OTLP push, not by scraping | Accepted | `/actuator/prometheus` stays ADMIN-only. The OTLP registry pushes every 60 s, so `rate()` panels need about 2 minutes of data before they show anything |
| Container image is 508 MB | Accepted | Alpine JRE 26 plus the dependencies (Kafka, Mongo, Netty, OTel). A jlink'd runtime or CDS/AOT cache would shrink it or speed up startup; not done |
| Compose `${VAR:?}` breaks every profile | Avoided | Compose interpolates the whole file before applying profiles, so the app's JWT keys use `:-` and the app itself fails fast when they are missing |
| Windows line endings in `mvnw` | Fixed | `.gitattributes` forces LF for `mvnw` and `*.sh`; with CRLF the Linux image build fails |
| Request work ran on Lettuce's single I/O thread | **Found and fixed (Stage 9, load test)** | Lettuce emits results on its event loop, and the app shares one Redis connection, so one thread. Every operator after a cache call, down to writing the HTTP response, ran there: one thread at 37 s CPU, cache calls timing out at 200 ms, every product read falling back to Postgres, R2DBC pool saturated (20 busy, 169 waiting). Fix: `publishOn(parallel())` after every Redis call. `ProductApiIT#cachedReadsNeverContinueOnTheRedisIoThread` fails without it. BlockHound cannot see this: nothing blocks, one thread is just overloaded |
| Capacity on a single dev machine | Measured, not sized | App, Kafka, Postgres, Mongo, Grafana stack, in-process partner simulator and k6 share one 12-vCPU / 8 GB Docker VM. At 100 browse/s + 10 orders/s the VM is CPU-saturated and the saga falls behind (it drains after the run). The JIT is still compiling during a 60 s run on a fresh JVM. The sustainable rate was not measured: the run was stopped for host memory pressure. Load figures from this machine do not size production |
| One-time library caches race under concurrency | Allow-listed in BlockHound | Jackson deserializer cache and Hibernate Validator metadata cache take locks on first use. Only concurrent first requests on a cold JVM reveal them (Stage 9 race tests). Under BlockHound that is a 500; in production, a microsecond wait |
