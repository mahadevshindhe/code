# Architecture Diagrams

Thirteen views of the Reactive Commerce Platform. Each one is drawn from the code as it is, and
the notes under it are what a solution architect would point out in a design review. Class names
are real; search for them to read the code behind a box.

1. [High-level system architecture](#1-high-level-system-architecture)
2. [WebFlux request-processing flow](#2-webflux-request-processing-flow)
3. [Reactor execution model](#3-reactor-execution-model)
4. [Netty event-loop architecture](#4-netty-event-loop-architecture)
5. [Reactive database communication](#5-reactive-database-communication)
6. [WebClient partner communication](#6-webclient-partner-communication)
7. [Reactive security filter chain](#7-reactive-security-filter-chain)
8. [Kafka event-driven architecture](#8-kafka-event-driven-architecture)
9. [Saga workflow](#9-saga-workflow)
10. [Outbox pattern](#10-outbox-pattern)
11. [Reactive error-handling flow](#11-reactive-error-handling-flow)
12. [Production observability architecture](#12-production-observability-architecture)
13. [Deployment architecture](#13-deployment-architecture)

---

## 1. High-level system architecture

```mermaid
flowchart LR
    client["Clients<br/>(web, mobile, k6)"]
    subgraph app["reactive-commerce-platform (one Spring Boot 4.2 process, Netty)"]
        direction TB
        edge["Edge WebFilters<br/>correlation id, CORS, JWT, rate limit"]
        subgraph ctx["Bounded contexts (package by context, hexagonal inside)"]
            auth[auth]
            customer[customer]
            catalog[catalog]
            inventory[inventory]
            order[order + saga]
            payment[payment]
            shipment[shipment]
            notification[notification]
        end
        platform["platform: error, security, messaging (outbox, relay),<br/>client (WebClient factory), observability"]
        sim["simulator (dev / test only)<br/>warehouse, carriers, payment, catalog feed"]
    end
    pg[("PostgreSQL 18<br/>R2DBC + Flyway")]
    mongo[("MongoDB 8<br/>replica set")]
    redis[("Redis 8")]
    kafka[["Kafka 4.4 (KRaft)"]]
    partners["External partners<br/>(HTTP)"]
    otel["OTLP collector<br/>Grafana LGTM"]

    client -->|"HTTPS, SSE, WebSocket"| edge --> ctx
    ctx --> platform
    customer & inventory & order & payment & shipment & auth & catalog --> pg
    catalog -->|reviews| mongo
    notification --> mongo
    catalog -->|cache-aside| redis
    edge -->|login limiter| redis
    platform <-->|outbox relay, listeners| kafka
    inventory & shipment & payment & catalog -->|WebClient| partners
    partners -.->|in dev| sim
    app -->|metrics, traces, logs| otel
```

- **One deployable, eight bounded contexts** (ADR-001). Contexts talk through application services
  or Kafka messages, never through each other's repositories. Splitting a context into its own
  service later means moving a package and replacing in-process calls with the messages that
  already exist.
- **Polyglot persistence on purpose**: Postgres for anything transactional (orders, stock, money,
  outbox); MongoDB for documents that are append-heavy and need change streams (reviews,
  notifications); Redis for disposable data (cache, rate-limit counters).
- **Kafka is the only way the saga advances**, so the order flow survives a crash at any point.
- **The simulator is a real Netty server** inside the dev and test process, so the WebClient code paths
  (timeouts, retries, circuit breakers) are exercised over real HTTP. In prod it is off.

## 2. WebFlux request-processing flow

```mermaid
sequenceDiagram
    autonumber
    participant N as Netty channel (event loop)
    participant H as HttpWebHandlerAdapter
    participant F as WebFilter chain
    participant D as DispatcherHandler
    participant M as HandlerMapping<br/>(RouterFunction / RequestMapping / WebSocket)
    participant A as HandlerAdapter + argument resolvers
    participant C as Controller / HandlerFunction
    participant R as HandlerResultHandler
    participant E as GlobalErrorWebExceptionHandler (order -2)

    N->>H: HTTP request (bytes decoded to ServerHttpRequest)
    H->>F: ServerWebExchange
    Note over F: CorrelationIdWebFilter -> Security (AuthenticationWebFilter,<br/>AuthorizationWebFilter) -> ...
    F->>D: chain.filter(exchange)
    D->>M: getHandler(exchange)
    M-->>D: handler (first mapping that matches, by order)
    D->>A: handle(exchange, handler)
    A->>A: decode body (Jackson 3, non-blocking), validate (@Valid)
    A->>C: invoke -> returns Mono / Flux (ASSEMBLY only, nothing runs yet)
    C-->>A: Publisher
    A->>R: HandlerResult
    R->>N: subscribe + encode + write (THIS is when the work runs)
    alt any error signal (from filter, handler, encoder)
        R--xE: onError
        E->>N: RFC 9457 problem+json (unless the response is already committed)
    end
```

- **Assembly versus subscription** is the core idea: the controller returns a description of work.
  The framework subscribes when it writes the response, so the work runs at step 10, not step 8.
- **Handler mappings are ordered**: `PriceWebSocketHandler` registers a `SimpleUrlHandlerMapping` at
  order -1, the functional `ProductRouter` and the annotated controllers follow. Both programming
  models run on the same `DispatcherHandler` (ADR-012).
- **One error handler for everything**: a `@RestControllerAdvice` only sees annotated controllers.
  A `WebExceptionHandler` at order -2 also sees errors from filters, functional routes and
  encoders (ADR-008).
- **Committed responses cannot be rewritten**: once SSE headers are sent, a late error can only
  terminate the stream, which `GlobalErrorWebExceptionHandler` checks before writing.

## 3. Reactor execution model

```mermaid
flowchart TB
    subgraph assembly["Assembly time (no thread does any work)"]
        direction LR
        src["Mono.fromCallable / R2DBC query / WebClient call"] --> op1["map"] --> op2["flatMap"] --> op3["timeout"] --> op4["subscribeOn / publishOn"]
    end
    subgraph subscription["Subscription time (bottom-up)"]
        direction RL
        sub["Subscriber (framework writing the response)"] -->|"subscribe()"| op4b["operators link up"] -->|"subscribe()"| srcb["source"]
    end
    subgraph execution["Execution time (top-down, request(n) controls the pace)"]
        direction LR
        s2["source emits onNext"] --> o2["operators transform"] --> d2["subscriber"]
        d2 -.->|"request(n): backpressure"| s2
    end
    assembly --> subscription --> execution

    subgraph schedulers["Where code runs"]
        el["Netty event loops<br/>(reactor-http-*, reactor-tcp-*, lettuce-*)<br/>never block"]
        par["Schedulers.parallel()<br/>CPU work, timers"]
        be["Schedulers.boundedElastic()<br/>isolated blocking: bcrypt, Kafka send()"]
    end
```

- **A chain runs on whatever thread delivers the signal**. Without `publishOn`/`subscribeOn` the
  code after an R2DBC query runs on the R2DBC event loop, and the code after a Redis call runs on
  Lettuce's single I/O thread. Stage 9's load test found the second one serving HTTP responses
  (see `RedisProductCache`).
- **`subscribeOn` moves the subscription** (and a synchronous source); **`publishOn` moves
  everything downstream of it**. `OutboxRelay` uses both: the blocking-capable `send()` is
  subscribed on boundedElastic, and its completion is published on parallel to get off Kafka's
  producer thread.
- **Context flows upstream** with the subscription (`contextWrite` is read by operators above it),
  which is why `CorrelationIdWebFilter` writes the id once and every layer below can read it.

## 4. Netty event-loop architecture

```mermaid
flowchart LR
    subgraph boss["Server boss group"]
        acc["accept()"]
    end
    subgraph http["reactor-http-epoll-N (one per core)"]
        el1["event loop 1<br/>many connections"]
        el2["event loop 2"]
        eln["event loop N"]
    end
    subgraph clients["Client event loops (each library owns its own)"]
        tcp["reactor-tcp-*<br/>R2DBC Postgres"]
        lett["lettuce-*<br/>Redis: ONE connection, ONE thread"]
        mongo["MongoDB Netty stream"]
        wc["WebClient pools<br/>one per partner"]
    end
    kafka["Kafka client threads<br/>(NOT event loops:<br/>consumer poll threads, producer I/O thread)"]
    be["boundedElastic<br/>blocking isolation"]

    acc --> el1 & el2 & eln
    el1 -->|"non-blocking call"| tcp
    el1 -->|"non-blocking call"| lett
    el1 -->|"non-blocking call"| wc
    el2 --> mongo
    el1 -.->|"subscribeOn: only when a call can block"| be
    be -.-> kafka
```

- **A handful of threads serve thousands of connections**, as long as no one blocks them. A blocked
  event loop stalls every connection pinned to it, which is why BlockHound runs in every
  integration test (ADR-009) and why `AuthService` hashes passwords on boundedElastic.
- **Each driver brings its own loops**. A response from Postgres arrives on `reactor-tcp-*`, not
  on the HTTP loop that started the request. Correct, but it means hot paths can concentrate on
  one driver's thread: Lettuce multiplexes every command over one connection.
- **Kafka is not reactive**: `spring-kafka` uses poll threads and a producer I/O thread. The bridge
  (`Mono.fromFuture`, `Mono`-returning `@KafkaListener`s) must respect that `send()` can block for
  `max.block.ms`.

## 5. Reactive database communication

```mermaid
sequenceDiagram
    autonumber
    participant S as InventoryService
    participant T as TransactionalOperator
    participant P as r2dbc-pool (max 20, acquire 3s)
    participant D as R2DBC Postgres driver (reactor-tcp)
    participant PG as PostgreSQL

    S->>T: transactional(reserve lines)
    T->>P: acquire connection (async; waits in a queue, not on a thread)
    P-->>T: connection
    T->>D: BEGIN
    loop each line, concatMap (ordered, one at a time)
        S->>D: UPDATE inventory_items SET reserved = reserved + :q<br/>WHERE product_id = :p AND on_hand - reserved >= :q
        D->>PG: Extended query protocol (bind, execute)
        PG-->>D: rows updated (0 = insufficient stock)
        D-->>S: Mono<Long>
    end
    S->>D: INSERT reservation + lines
    alt any error (e.g. InsufficientStockException)
        T->>D: ROLLBACK
    else
        T->>D: COMMIT
    end
    T->>P: release connection
```

- **Concurrency safety comes from atomic conditional SQL**, not from locks held across the network:
  the `WHERE on_hand - reserved >= :q` clause makes overselling impossible
  (`InventoryApiIT#concurrentReservationsNeverOversell`).
- **The pool is the real capacity limit**. A request waiting for a connection consumes no thread,
  but it does wait. Stage 9 saw 169 waiters when a slow Redis path pushed every read to Postgres.
- **Transactions are bound to the subscription**, not to a thread. `TransactionalOperator` (or
  `@Transactional` on a method returning `Mono`) keeps the connection in the Reactor Context.
- **Mixed tooling, each where it fits**: Spring Data repositories for simple CRUD,
  `R2dbcEntityTemplate.insert` for app-assigned ids, `DatabaseClient` for conditional updates,
  `FOR UPDATE SKIP LOCKED` and keyset paging.

## 6. WebClient partner communication

```mermaid
flowchart LR
    svc["Application service<br/>(e.g. PaymentService)"] --> port["Port interface<br/>PaymentGateway"]
    port --> adapter["Adapter<br/>PaymentGatewayClient"]
    subgraph chain["Resilience chain, innermost first"]
        direction LR
        call["WebClient call<br/>(own connection pool,<br/>connect + response timeouts)"] --> bh["Bulkhead<br/>25 in flight, no queue"] --> to["timeout 2s<br/>per attempt"] --> cb["CircuitBreaker<br/>50% of 20 calls"] --> rt["retry<br/>transient only, jittered backoff"] --> tr["translate<br/>PartnerErrors -> ExternalServiceException"]
    end
    adapter --> call
    tr --> svc
    call <-->|"HTTP + Idempotency-Key + X-Correlation-Id"| partner["Partner API<br/>(simulator in dev/test)"]
```

- **One `WebClient` per partner** (`PartnerWebClientFactory`), each with its own connection pool and
  timeouts, so one slow partner cannot exhaust connections for the others.
- **Order of operators matters**: retry wraps the breaker, so each attempt is counted; the
  breaker wraps the timeout, so a slow call counts as a failure; the bulkhead is innermost, so
  only admitted calls reach the network. Rejections (full bulkhead, open circuit) are not
  retried: retrying a rejection only adds load.
- **Business outcomes are values, not errors**: a declined card (402) returns
  `Authorization(approved=false)` and never trips the breaker
  (`PaymentResilienceScenarioTest#declinesAreBusinessOutcomesAndNeverOpenTheCircuit`).
- **POST is retried only because of the idempotency key**, which the partner uses to return the
  first result instead of charging twice.

## 7. Reactive security filter chain

```mermaid
flowchart TB
    req["Request"] --> cid["CorrelationIdWebFilter<br/>(validates or generates X-Correlation-Id)"]
    cid --> cors["CorsWebFilter"]
    cors --> authn["AuthenticationWebFilter (bearer)<br/>NimbusReactiveJwtDecoder: RS256 signature,<br/>issuer, expiry"]
    authn -->|"invalid token"| e401["401 problem+json<br/>WWW-Authenticate: Bearer error=invalid_token"]
    authn --> ctx["ReactorContextWebFilter<br/>SecurityContext into the Reactor Context"]
    ctx --> authz["AuthorizationWebFilter<br/>path rules (SecurityConfiguration)"]
    authz -->|"anonymous"| e401b["401"]
    authz -->|"wrong role"| e403["403"]
    authz --> handler["Handler"]
    handler --> pre["@PreAuthorize ownership<br/>CustomerAccess.isSelfOrAdmin, CurrentUser"]
    pre -->|"not the owner"| e403b["403 (customers) / 404 (orders)"]

    subgraph issuer["Token issuing (POST /api/v1/auth/token)"]
        rl["RedisRateLimiter<br/>5/min per user, 100/min per IP"] --> pw["bcrypt on boundedElastic<br/>dummy hash for unknown users"] --> jwt["JwtTokenIssuer (RS256, 15 min)"]
    end
```

- **Stateless resource server**: every request carries its JWT, CSRF is off (no cookies), and
  nothing is stored server-side. The same app issues the tokens (ADR-004); in a larger estate the
  decoder points at an external issuer's JWKS and nothing else changes.
- **Two layers of authorization**: coarse path and role rules in the filter chain, object-level
  ownership in `@PreAuthorize` (IDOR protection). Another customer's order returns 404, so ids
  cannot be probed.
- **Brute force is stopped before bcrypt**, so a flood cannot burn CPU, and the response for an
  unknown user takes as long as for a wrong password (no account enumeration).
- **Errors from the chain use the same problem+json format** as everything else, because the entry
  point and access-denied handler delegate to `GlobalErrorWebExceptionHandler`.

## 8. Kafka event-driven architecture

```mermaid
flowchart LR
    subgraph app["reactive-commerce-platform"]
        ob[("outbox_events")]
        relay["OutboxRelay<br/>(SKIP LOCKED, 200 ms)"]
        saga["OrderSagaListener<br/>group order-saga"]
        inv["InventoryCommandListener<br/>group inventory"]
        pay["PaymentCommandListener<br/>group payment"]
        shp["ShipmentCommandListener<br/>group shipment"]
        ntf["NotificationService<br/>group notification"]
    end
    oe[["orders.events"]]
    ic[["inventory.commands"]]
    ie[["inventory.events"]]
    pc[["payments.commands"]]
    pe[["payments.events"]]
    sc[["shipments.commands"]]
    se[["shipments.events"]]
    dlt[["*.DLT"]]

    ob --> relay --> oe & ic & pc & sc & ie & pe & se
    oe --> saga
    oe --> ntf
    ie & pe & se --> saga
    ic --> inv
    pc --> pay
    sc --> shp
    saga & inv & pay & shp -->|"write via outbox"| ob
    inv & pay & shp & saga & ntf -.->|"after retries / unreadable"| dlt
```

- **Commands and events are separate topics**: `*.commands` have one consumer (the owning context),
  `*.events` can have many. The order id is the message key, so one order's messages stay in one
  partition, in order.
- **Every write goes through the outbox**, including those made by listeners, so "do the work and
  publish the next message" is a single database transaction.
- **At-least-once delivery, exactly-once effect**: each consumer records the event id in
  `processed_events` inside its own transaction (`IdempotentHandler`); notifications use a unique
  index in Mongo instead.
- **Poison messages go to `<topic>.DLT`** with the original topic and root cause in headers. An
  unreadable message is not retried. Topic routing is an exhaustive `switch` over the sealed
  `CommerceMessage` hierarchy (`Topics.of`), so a new message type without a topic does not compile.

## 9. Saga workflow

```mermaid
stateDiagram-v2
    [*] --> STARTED: POST /orders (OrderPlaced)
    STARTED --> AWAITING_INVENTORY: ReserveInventory
    AWAITING_INVENTORY --> AWAITING_PAYMENT: InventoryReserved / AuthorizePayment
    AWAITING_INVENTORY --> FAILED: InventoryRejected / OrderCancelled
    AWAITING_PAYMENT --> AWAITING_SHIPMENT: PaymentAuthorized / CreateShipment
    AWAITING_PAYMENT --> FAILED: PaymentDeclined / ReleaseInventory + OrderCancelled
    AWAITING_SHIPMENT --> COMPLETED: ShipmentCreated / OrderConfirmed
    AWAITING_SHIPMENT --> FAILED: ShipmentFailed / VoidPayment + ReleaseInventory + OrderCancelled
    COMPLETED --> [*]: status CONFIRMED
    FAILED --> [*]: status CANCELLED
```

- **Orchestration for the core flow** (ADR-005): `OrderSaga.decide(order, message, now)` is a pure
  function from (state, message) to (new state, outgoing commands). No I/O, so every path is a
  plain unit test (`OrderSagaTest`).
- **Compensation runs in reverse order** of what succeeded. A failed shipment voids the payment
  and then releases the stock (`OrderFlowIT#failedShipmentVoidsThePaymentAndReleasesStock`).
- **Unexpected or late messages are ignored**: `decide` returns empty when a message does not fit
  the current step. That is what makes redelivery and cross-partition reordering harmless.
- **Choreography for side effects**: notifications react to `orders.events` and the saga does not
  know they exist.

## 10. Outbox pattern

```mermaid
sequenceDiagram
    autonumber
    participant API as OrderService.place
    participant DB as PostgreSQL
    participant R as OutboxRelay (every 200 ms)
    participant K as Kafka
    participant L as Listener (e.g. inventory)

    API->>DB: BEGIN
    API->>DB: INSERT orders, order_lines
    API->>DB: INSERT outbox_events (envelope, traceparent, published_at NULL)
    API->>DB: COMMIT (both or neither)
    R->>DB: BEGIN; SELECT ... WHERE published_at IS NULL<br/>ORDER BY created_at LIMIT 100 FOR UPDATE SKIP LOCKED
    loop each row, in order
        R->>K: send (span parent = stored traceparent)
        K-->>R: ack (acks=all, idempotent producer)
    end
    R->>DB: UPDATE published_at = now(); COMMIT
    Note over R,K: Crash after send, before commit: the batch is sent again.<br/>At-least-once, so consumers deduplicate.
    K->>L: record
    L->>DB: BEGIN; INSERT processed_events ON CONFLICT DO NOTHING
    alt first time
        L->>DB: do the work + INSERT outbox_events (next step); COMMIT
    else duplicate
        L->>DB: COMMIT (no effect)
    end
    Note over DB: OutboxMaintenance: delete published rows after 7 days,<br/>gauges commerce.outbox.pending / oldest.age
```

- **Removes the dual-write problem**: writing to Postgres and Kafka separately can lose a message
  or publish one for a rolled-back change. Here the message is data in the same transaction.
- **`SKIP LOCKED` lets several app instances relay in parallel** without waiting on each other.
  Per-key ordering holds within one relay; across instances the saga's tolerance of out-of-place
  messages covers the rare reordering (blueprint risks).
- **The trace survives the hop**: each row stores the W3C `traceparent`, and the relay resumes it, so
  one order is one trace in Tempo from `POST /orders` to the shipment
  (`OrderFlowIT#oneOrderIsOneTraceAcrossKafkaHops`).
- **Alert on age, not count**: `commerce.outbox.oldest.age` grows when Kafka is down or the relay is
  stuck, while the pending count is normal under load.

## 11. Reactive error-handling flow

```mermaid
flowchart TB
    subgraph sources["Where errors start"]
        val["Validation<br/>(@Valid, RequestValidator)"]
        dom["Domain<br/>BusinessRuleException, InsufficientStockException"]
        db["Database<br/>unique / FK violation (SqlStates)"]
        ext["Partners<br/>timeouts, 5xx, open circuit"]
        sec["Security<br/>401 / 403"]
        bug["Bugs<br/>any other exception"]
    end
    val & dom & db & ext & sec & bug --> local
    local{"Handled locally?"}
    local -->|"recover: onErrorResume<br/>(duplicate key -> existing order,<br/>cache failure -> skip cache)"| ok["normal value"]
    local -->|"translate: onErrorMap<br/>(DataIntegrity -> ConflictException,<br/>WebClient -> ExternalServiceException)"| app["sealed ApplicationException"]
    local -->|"no"| app
    app --> geh["GlobalErrorWebExceptionHandler<br/>pattern-matching switch"]
    geh --> pd["RFC 9457 ProblemDetail<br/>type, title, status, detail, instance<br/>+ errorCode, correlationId, traceId, errors[]"]
    geh -->|"5xx"| log["ERROR log with stack trace<br/>(4xx: DEBUG only)"]
    geh -->|"RateLimitedException"| ra["Retry-After header"]
```

- **Errors are signals, not exceptions thrown across threads**. A thrown exception inside an
  operator becomes an `onError` signal and travels down the same chain as data.
- **Recover close to the cause, translate at the boundary**: services recover where the business
  meaning is clear; adapters translate infrastructure errors into the sealed
  `ApplicationException` hierarchy; one handler maps the hierarchy to HTTP with an exhaustive
  `switch`, so a new category without a mapping does not compile.
- **Clients get a stable machine-readable `errorCode`** plus the `correlationId` to quote to
  support. Stack traces never leave the server, and 5xx details are generic.
- **Message consumers have their own path**: retry with backoff, then the dead-letter topic
  (diagram 8). They never use HTTP errors.

## 12. Production observability architecture

```mermaid
flowchart LR
    subgraph app["App instance"]
        mm["Micrometer Observation API<br/>HTTP server/client, R2DBC pool,<br/>Kafka listener/template, Redis, Mongo"]
        biz["Business metrics<br/>commerce.orders.completed,<br/>commerce.order.saga.duration,<br/>commerce.order.place (tap),<br/>commerce.outbox.*"]
        tr["Micrometer Tracing -> OTel bridge<br/>context propagation: auto<br/>traceparent across the outbox"]
        logs["Logback structured logs (ECS JSON)<br/>traceId, spanId, correlationId"]
        prom["/actuator/prometheus (ADMIN)"]
        health["/actuator/health/liveness, /readiness"]
    end
    subgraph lgtm["OTLP collector + Grafana LGTM"]
        col["OTel Collector :4318"]
        p[("Prometheus")]
        t[("Tempo")]
        l[("Loki")]
        g["Grafana<br/>dashboard: Reactive Commerce Platform"]
    end
    k8s["Orchestrator<br/>(compose healthcheck / k8s probes)"]

    mm & biz -->|"OTLP push, 60 s"| col
    tr -->|"OTLP spans"| col
    logs -->|"OTLP logs + stdout"| col
    col --> p & t & l --> g
    health --> k8s
```

- **One instrumentation API (Observation)** produces metrics and spans together, so a slow request
  in a histogram links to its trace through exemplars.
- **Three correlation keys**: `traceId` (machine, across services), `correlationId` (human, quoted in
  error responses and kept across Kafka hops), and the order id (business).
- **Liveness never includes dependencies**: a database outage must make the app unready, not get it
  restarted in a loop.
- **Tag cardinality is bounded** in business metrics (`outcome`, `failed_at`), never ids or free text.

## 13. Deployment architecture

```mermaid
flowchart TB
    users["Users"] --> lb["Load balancer / ingress<br/>TLS, forwarded headers"]
    lb --> a1 & a2 & a3
    subgraph apps["App instances (stateless, any number)"]
        a1["app #1<br/>JRE 26, non-root, layered image"]
        a2["app #2"]
        a3["app #3"]
    end
    subgraph data["Managed data services"]
        pg[("PostgreSQL<br/>primary + replica")]
        mg[("MongoDB<br/>replica set")]
        rd[("Redis")]
        kf[["Kafka cluster<br/>replication 3"]]
    end
    obs["OTLP collector -> metrics, traces, logs backend"]
    sec["Secret store<br/>JWT keys, DB credentials"]
    a1 & a2 & a3 --> pg & mg & rd & kf
    a1 & a2 & a3 -.-> obs
    sec -.->|"env vars at start"| apps

    subgraph local["Local: docker compose --profile app up"]
        lc["app + postgres + mongo (rs0) + redis + kafka (2 listeners) + otel-lgtm"]
    end
```

- **Instances are interchangeable**: no session state, JWTs are self-contained, rate limits and
  cache live in Redis, and the outbox relay coordinates through `SKIP LOCKED`. Scaling out is
  adding instances.
- **Graceful shutdown**: SIGTERM stops accepting connections, drains in-flight requests (20 s per
  phase), stops listeners and the relay, then exits. The orchestrator's grace period must be
  longer (compose: 30 s).
- **Secrets only from the environment**: JWT keys as `base64:` or `file:` PEM, database
  credentials as `SPRING_*` variables. Nothing in images or YAML.
- **In production, size Kafka partitions for the consumer count**: 3 partitions per topic means at
  most 3 instances consume a group in parallel. Raise `messaging.topics.partitions` before scaling
  past that, and set `messaging.topics.replicas` to 3.
- **Spring Cloud Gateway is optional** at the edge (ADR-007). The app already does JWT, rate
  limiting, CORS and correlation ids in `WebFilter`s.
