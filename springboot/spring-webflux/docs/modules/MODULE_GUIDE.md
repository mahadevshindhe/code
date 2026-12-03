# Module Guide

One section per module. Each covers the architecture, the patterns, the files to read, the
execution flow, API examples, the tests that pin it, production considerations, and
interview questions for a senior Java architect, with short model answers.

All paths are under `src/main/java/com/example/reactivecommerce/` unless they start with `src/test`.

- [Platform](#platform-cross-cutting) · [Auth](#auth) · [Customer](#customer) · [Catalog](#catalog)
  · [Inventory](#inventory) · [Order](#order) · [Payment](#payment) · [Shipment](#shipment)
  · [Notification](#notification) · [Simulator and lab](#simulator-and-lab)

---

## Platform (cross-cutting)

**Architecture.** The plumbing every context relies on, kept out of business packages: the error
model (`platform/error`), security (`platform/security`), messaging (`platform/messaging`),
partner HTTP clients (`platform/client`), correlation ids (`platform/web`, `platform/observability`),
SQL-state translation (`platform/persistence`) and rate limiting (`platform/ratelimit`).

**Patterns.** Sealed exception hierarchy with an exhaustive `switch`; a single `WebExceptionHandler`;
transactional outbox and polling relay; idempotent consumer; factory for per-partner `WebClient`s;
`ThreadLocalAccessor` bridging Reactor Context to MDC.

**Important files.** `GlobalErrorWebExceptionHandler`, `ApplicationException`, `ErrorCode`,
`SecurityConfiguration`, `JwtConfiguration`, `Outbox`, `OutboxRelay`, `OutboxMaintenance`,
`IdempotentHandler`, `KafkaConfiguration`, `MessageCodec`, `PartnerWebClientFactory`, `PartnerErrors`,
`CorrelationIdWebFilter`, `RedisRateLimiter`.

**Execution flow.** A request passes `CorrelationIdWebFilter` (it validates or creates the id and
writes it to the Reactor Context), then the security filters, then the handler. Any error signal
ends in `GlobalErrorWebExceptionHandler`, which builds a `ProblemDetail`. Writes that must reach
Kafka call `Outbox.append` inside the caller's transaction; `OutboxRelay` publishes later.

**Tests.** `GlobalErrorWebExceptionHandlerTest`, `CorrelationIdWebFilterTest` (header injection),
`JwtConfigurationTest`, `OutboxMaintenanceIT`, `ApplicationIT` (BlockHound canary, problem format).

**Production considerations.** Correlation ids from clients are length- and charset-checked
before they reach logs or headers. The outbox gauge `commerce.outbox.oldest.age` is the alert
that catches a stuck relay. `/actuator/prometheus` is ADMIN-only.

**Interview questions**
1. *Why one `WebExceptionHandler` instead of `@RestControllerAdvice`?* Advice only covers annotated
   controllers. Errors from `WebFilter`s, functional routes and encoders bypass it. A handler at
   order -2 sees all of them and keeps one error format.
2. *Why a sealed `ApplicationException`?* The handler's `switch` is checked by the compiler: a new
   category without an HTTP mapping does not compile. Each bounded context extends the
   `non-sealed` subclasses freely.
3. *How does the correlation id reach a log line written on another thread?*
   `spring.reactor.context-propagation=auto` plus `CorrelationIdThreadLocalAccessor`: Reactor
   restores ThreadLocals (MDC) from the subscriber Context at each operator, whatever thread runs it.
4. *What does the outbox guarantee, and what does it not?* No message is lost or published for a
   rolled-back change. Delivery is at-least-once, so duplicates are possible and consumers must
   deduplicate. Ordering across relay instances is not strict.

---

## Auth

**Architecture.** The app is its own OAuth2-style token issuer and resource server (ADR-004).
`AuthService` owns login and signup, `JwtTokenIssuer` signs RS256 tokens, and Spring Security's
reactive resource server validates them on every request.

**Patterns.** Timing-safe login (a dummy bcrypt hash for unknown users); CPU-heavy work isolated
on `boundedElastic`; signup and customer creation in one transaction; fail-fast key loading;
brute-force limiting before password verification.

**Important files.** `auth/application/AuthService`, `auth/api/AuthController`, `AdminBootstrap`,
`platform/security/JwtTokenIssuer`, `JwtConfiguration`, `SecurityConfiguration`, `CurrentUser`,
`customer/api/CustomerAccess`, `platform/ratelimit/RedisRateLimiter`.

**Execution flow (login).** `POST /auth/token` → two Redis counters (user, client IP) in a Lua
script → over the limit: 429 with `Retry-After` → otherwise load the account → bcrypt
`matches` on `boundedElastic` → issue a JWT (15 min, claims `roles`, `customer_id`,
`preferred_username`) with `Cache-Control: no-store`.

**API examples**
```http
POST /api/v1/auth/signup   {"email":"a@b.com","fullName":"A","password":"a long enough password"}
→ 201 {"customerId":"...","token":{"accessToken":"eyJ...","tokenType":"Bearer","expiresIn":900}}
POST /api/v1/auth/token    {"username":"a@b.com","password":"wrong"}   → 401 (same body as unknown user)
(6th attempt in a minute)                                             → 429, Retry-After: 37
```

**Tests.** `SecurityIT` (401/403 shapes, tampered token, IDOR, indistinguishable failures, rate
limit, concurrent signups), `AuthServiceTest`, `JwtConfigurationTest`.

**Production considerations.** Keys come from `file:` or `base64:` locations, and the app refuses
to start without them in `prod`. Rotating the key invalidates live tokens; for zero-downtime
rotation publish a JWKS with both keys. The rate limiter fails open if Redis is down. Set
`server.forward-headers-strategy` behind a proxy.

**Interview questions**
1. *Why must bcrypt not run on the event loop?* A hash takes on the order of 100 ms of CPU. On an
   event loop it stalls every connection that loop serves.
2. *How do you stop user enumeration?* The same status, body and timing for "unknown user" and
   "wrong password": hash against a dummy hash when the user does not exist.
3. *Why rate-limit in Redis rather than in memory?* Limits must hold across instances, and the
   keys (usernames) are unbounded. The Lua script makes INCR and EXPIRE atomic, so no counter
   lives forever.
4. *Fail open or fail closed when the limiter's store is down?* Here, open, because a Redis outage
   must not become a login outage. For limits that protect money, choose closed.
5. *Where does object-level authorization belong?* Not in path rules. `@PreAuthorize` with the
   resource id (`CustomerAccess.isSelfOrAdmin`) or the query itself (orders filtered by the
   token's customer, a 404 for others).

---

## Customer

**Architecture.** Classic CRUD context with an annotated controller, application service, domain
record, and a Spring Data R2DBC adapter behind a port.

**Patterns.** Optimistic locking (`version`), DTOs separate from domain and entities, streaming
export, offset paging with an allow-listed sort.

**Important files.** `customer/api/CustomerController`, `CustomerDtos`, `CustomerAccess`,
`customer/application/CustomerService`, `customer/domain/Customer`,
`customer/infrastructure/persistence/R2dbcCustomerRepository`.

**Execution flow (update).** `PUT /customers/{id}` with `version` → `@PreAuthorize` ownership →
load → apply the change in the domain record → save with a version check → a stale version gives
409 `CONCURRENT_MODIFICATION`.

**API examples**
```http
PUT /api/v1/customers/{id}   {"version":0,"fullName":"New Name"}   → 200, or 409 on a stale version
GET /api/v1/customers/export  Accept: application/x-ndjson          → one JSON object per line, streamed
```

**Tests.** `CustomerApiIT#concurrentUpdatesOfTheSameVersionLetExactlyOneWin`,
`CustomerControllerTest` (web slice with the real security config), `CustomerServiceTest`.

**Production considerations.** NDJSON export streams rows with backpressure, so memory stays flat
however many customers there are. Offset paging is fine for back-office lists; use keyset paging
for deep pages (see Order).

**Interview questions**
1. *Optimistic or pessimistic locking in a reactive app?* Optimistic: a pessimistic lock would hold a
   pooled connection for the whole user think-time.
2. *Why NDJSON over a JSON array for exports?* Each element is written as it arrives, the client can
   process incrementally, and the server never builds the whole list.
3. *Why not return the entity from the controller?* It couples the API to the schema and leaks
   fields; DTOs version independently.

---

## Catalog

**Architecture.** The richest read side. Products live in Postgres and are served through a
functional `RouterFunction` (`ProductRouter`, `ProductHandler`), with a Redis cache-aside in
front. Reviews and ratings live in MongoDB. Price changes are a hot stream (`PriceTicker`, a
`Sinks.Many`) exposed over SSE and WebSocket. A partner feed import runs with bounded
concurrency.

**Patterns.** Cache-aside with degrade-on-failure and evict-after-write; hot multicast sink with
best-effort delivery; `switchMap` subscription replacement; Mongo aggregation pipeline;
`flatMap` with a concurrency limit as backpressure.

**Important files.** `catalog/api/ProductRouter`, `ProductHandler`, `PriceWebSocketHandler`,
`ReviewController`, `catalog/application/ProductService`, `PriceTicker`, `ReviewService`,
`catalog/infrastructure/cache/RedisProductCache`, `mongo/MongoReviewRepository`,
`http/CatalogFeedClient`.

**Execution flow (cached read).** `GET /products/{id}` → `ProductService.get` → Redis `GET`
(200 ms timeout, then `publishOn(parallel)`) → hit: return → miss or Redis error: Postgres →
`put` in Redis (errors ignored) → response. Writes go to the database first and evict second.

**API examples**
```http
GET  /api/v1/products?category=audio&page=0&size=20&sort=price,desc
GET  /api/v1/products/price-changes      Accept: text/event-stream
WS   /ws/prices                          → send {"productIds":["..."]}, receive matching changes
POST /api/v1/products/import?max=100     (ADMIN) → {"imported":97,"skipped":3}
```

**Tests.** `ProductApiIT` (cache, WebSocket filter and close codes, the Lettuce-thread
regression), `CatalogIntegrationsIT` (feed import, reviews, ratings, quotes), `ProductRouterTest`,
`ProductServiceTest`, `PriceTickerTest` (slow subscriber, concurrent publishers).

**Production considerations.** The cache's TTL (10 min) bounds staleness if an eviction is lost.
`PriceTicker` is per instance: with several instances, price changes must be fanned out (Redis
pub/sub or Kafka) for every client to see every change.

**Interview questions**
1. *Evict before or after the database write?* After. Evicting first lets a concurrent reader
   re-cache the old row between the eviction and the commit.
2. *What happens to a slow SSE client?* `directBestEffort` drops values for a subscriber without
   demand. It never blocks the publisher or other clients, and never buffers without bound.
3. *Why did the cache need `publishOn`?* Lettuce emits on its single I/O thread. Without a hop, the
   rest of every request ran there, which serialized all cache users (the Stage 9 load-test finding).
4. *`flatMap` versus `concatMap` versus `switchMap`?* Concurrent and unordered; one at a time and
   ordered; and cancel the previous one when a new item arrives (the WebSocket subscription
   change).
5. *When choose functional routes over annotations?* For composition (nesting, shared
   predicates and filters) and explicit wiring with no reflection. Annotations are clearer for
   CRUD resources (ADR-012).

---

## Inventory

**Architecture.** Stock levels and reservations in Postgres, with atomic conditional updates. It is
called synchronously by admins and asynchronously by the saga (`InventoryCommandListener`).

**Patterns.** Conditional `UPDATE ... WHERE available >= :q` instead of read-then-write;
idempotent reservation by order id; Spring Data custom repository fragment (`StockItemOperations`
plus `Impl`); listener-side compensation in a new transaction.

**Important files.** `inventory/application/InventoryService`, `inventory/domain/Reservation`,
`StockItem`, `infrastructure/persistence/StockItemOperationsImpl`,
`infrastructure/messaging/InventoryCommandListener`, `infrastructure/http/WarehouseClient`.

**Execution flow (saga reserve).** `ReserveInventory` → `IdempotentHandler.once` → one transaction:
for each line in canonical order, a conditional update; insert the reservation; outbox
`InventoryReserved`. On `InsufficientStockException` the transaction is rollback-only, so a
**second** transaction records `InventoryRejected`.

**API examples**
```http
POST /api/v1/inventory/{productId}/restock   {"quantity":50}
GET  /api/v1/inventory/low-stock?threshold=5&limit=20
PUT  /api/v1/inventory/{productId}/sync      → pulls the count from the warehouse partner
```

**Tests.** `InventoryApiIT#concurrentReservationsNeverOversell`, reservation idempotency, and
`OrderFlowIT#redeliveredCommandHasNoSecondEffect`.

**Production considerations.** Lines are processed in a canonical order (sorted product ids), so
two reservations touching the same products cannot deadlock. A confirmed order keeps its stock
`reserved`; a commit-on-dispatch step is a known gap (blueprint).

**Interview questions**
1. *How do you prevent overselling without locks?* Put the check in the write: `UPDATE ... SET
   reserved = reserved + q WHERE on_hand - reserved >= q`. Zero rows updated means not enough stock.
2. *Why sort the lines before reserving?* Consistent lock order across transactions prevents
   deadlocks.
3. *Why a second transaction for the rejection event?* After a participant fails, the shared
   reactive transaction is marked rollback-only, so anything written in it is lost.

---

## Order

**Architecture.** The order aggregate, the saga orchestrator and the customer-facing API. Placing
an order writes the order and `OrderPlaced` in one transaction and returns 202. The saga then
advances on events from the other contexts.

**Patterns.** Idempotency key (unique constraint plus fallback lookup); pure-function state
machine (`OrderSaga.decide`); keyset pagination with an opaque cursor; `tap(Micrometer.observation)`;
metrics recorded only after commit.

**Important files.** `order/api/OrderController`, `order/application/OrderService`,
`order/domain/Order`, `OrderSaga`, `infrastructure/persistence/R2dbcOrderRepository`,
`infrastructure/messaging/OrderSagaListener`, `shared/events/CommerceMessage`, `Topics`.

**Execution flow.** `POST /orders` (Idempotency-Key) → existing order for the key? return it → price
the lines (catalog) → transaction: insert order + outbox `OrderPlaced` → 202. Later, for each
event: `once(order-saga, event)` → load → `decide` → update + outbox the next commands.

**API examples**
```http
POST /api/v1/orders   Idempotency-Key: 7f3c...   {"lines":[{"productId":"...","quantity":2}],"carrier":"fastship"}
→ 202 Location: /api/v1/orders/{id}   {"status":"PENDING","sagaStep":"STARTED",...}
GET  /api/v1/orders?limit=20&cursor=MjAyNi0xMi0w...   → {"items":[...],"nextCursor":"..."}
```

**Tests.** `OrderSagaTest` (every transition), `OrderFlowIT`: happy path, declined payment,
failed shipment compensation, insufficient stock, redelivery, poison message to DLT, paging
isolation, one trace per order, 10 concurrent duplicates → one order, metrics counted once.

**Production considerations.** Clients should poll the `Location` or use
`/notifications/live`. Saga duration and outcome metrics feed the dashboard. A stuck order
(PENDING for long) usually means a stuck relay or a DLT message.

**Interview questions**
1. *Orchestration or choreography?* Orchestration when the flow has an order and compensations,
   because the logic is in one place and testable. Choreography for independent side effects
   (notifications).
2. *How do you make `POST /orders` safe to retry?* A client-supplied idempotency key, a unique
   constraint on (customer, key), and on a conflict returning the existing order. Ten concurrent
   copies give one order (`OrderFlowIT`).
3. *Why keyset instead of offset paging?* Stable under concurrent inserts and O(page) at any
   depth. The cursor encodes `(created_at, id)` and is opaque to clients.
4. *Why keep `decide` pure?* Every path is a unit test without Kafka or a database. Redelivery is
   safe because unexpected messages give no decision.

---

## Payment

**Architecture.** Reacts to `AuthorizePayment` and `VoidPayment` commands, calls the payment
provider through `PaymentGateway` (port) and `PaymentGatewayClient` (adapter), and records the
outcome and the next event in one transaction.

**Patterns.** External call outside the database transaction; idempotency key towards the provider;
Resilience4j bulkhead, timeout, circuit breaker and retry chain; business declines as values.

**Important files.** `payment/application/PaymentService`, `PaymentGateway`,
`payment/infrastructure/PaymentGatewayClient`, `PaymentCommandListener`,
`platform/client/PartnerErrors`.

**Execution flow.** `AuthorizePayment` → gateway call (not in a transaction, so no connection is
held while waiting) → `once(payment, event)`: insert the payment, outbox `PaymentAuthorized` or
`PaymentDeclined`. Provider unavailable → declined with "Payment service unavailable" (a
documented shortcut).

**Tests.** `PaymentResilienceScenarioTest` (outage retried then reported; open circuit fails
fast; declines never open the circuit; per-attempt timeout; bulkhead rejects excess calls) and
`OrderFlowIT` (decline and void paths).

**Production considerations.** The breaker opens at 50% failures over 20 calls; alert on the open
state. Bulkhead rejections are ignored by the breaker (our overload is not the provider failing).
A real shop parks orders while the provider is down instead of cancelling them.

**Interview questions**
1. *Is retrying a payment POST safe?* Only with an idempotency key that the provider honours. Here the
   key is the order id.
2. *In which order do you compose retry, circuit breaker, timeout and bulkhead?*
   Retry(CircuitBreaker(Timeout(Bulkhead(call)))). Each attempt is counted by the breaker, a slow
   attempt counts as a failure, and rejections are not retried.
3. *Why call the provider outside the transaction?* A transaction would pin a pooled connection for
   the provider's latency, so under load the pool empties.

---

## Shipment

**Architecture.** Two jobs: synchronous carrier quotes for checkout (scatter-gather), and
asynchronous booking for the saga.

**Patterns.** Scatter-gather with a per-carrier time budget, where a failure is data; idempotent
booking via a key; failure translated into a compensating event.

**Important files.** `shipment/application/ShippingQuoteService`, `CarrierGateway`,
`shipment/infrastructure/http/CarrierClient`, `infrastructure/messaging/ShipmentCommandListener`.

**Execution flow (quotes).** `Flux.fromIterable(carriers).flatMap(quote.timeout(budget)
.onErrorResume(→ "no quote"))` → `collectList` → cheapest first plus the list of carriers that
gave no quote. Total latency is about the slowest carrier, capped by the budget.

**API example**
```http
GET /api/v1/shipping/quotes?weightGrams=1200
→ {"quotes":[{"carrier":"parcelco","price":...},...],"unavailable":["slowpost"]}
```

**Tests.** `CatalogIntegrationsIT#shippingQuotesGatherConcurrentlyWithinTheBudget`, `OrderFlowIT`
(brokenpost → `ShipmentFailed` → compensation).

**Interview questions**
1. *How do you keep a fan-out call within an SLA?* A timeout per branch, `onErrorResume` per branch
   (one carrier's failure is data), and concurrent `flatMap`.
2. *Why not `Mono.zip` the carriers?* `zip` fails or empties as a whole if one source does; here
   partial results are the point.

---

## Notification

**Architecture.** A choreographed consumer of `orders.events`. It stores customer-facing messages
in MongoDB and streams new ones to each customer over SSE, via a change stream.

**Patterns.** Idempotent consumer with a unique index (`eventId`); change stream with a
server-side filter; SSE heartbeat merged into the stream.

**Important files.** `notification/NotificationService`, `NotificationController`.

**Execution flow.** Kafka record → decode → `OrderPlaced` / `OrderConfirmed` / `OrderCancelled`
become a document (other types are ignored) → insert (duplicate key = redelivery, ignored). A
client on `/notifications/live` holds a change stream filtered on
`fullDocument.customerId = <token's customer>`, merged with a heartbeat every 15 s.

**Tests.** `OrderFlowIT#happyPathConfirmsTheOrderAndNotifiesTheCustomer` and
`#liveNotificationsStreamOnlyTheCustomersOwnEvents`. The second was checked by removing the
filter: it then fails, receiving another customer's events.

**Production considerations.** Change streams need a replica set. Each open SSE connection holds a
change-stream cursor. Heartbeats keep proxies from closing idle streams.

**Interview questions**
1. *Why a change stream rather than an in-memory sink?* It works across instances: whichever
   instance consumed the event, every instance's subscribers see the insert.
2. *Where must the per-customer filter run?* On the server, in the change-stream pipeline. Filtering
   on the client is a data leak, and filtering in the app wastes bandwidth.

---

## Simulator and lab

**Simulator** (`simulator/PartnerSimulator`). A Reactor Netty server with deterministic partner
behaviour: the warehouse, carriers (`slowpost` slow, `brokenpost` failing), payments (amounts
over 5000.00 declined; 4040.40 always 503; 4242.42 answers after 3 s) and a catalogue feed. It
runs on port 8089 in `dev`, on a random port in tests, and is off in `prod`.

**Lab** (`lab/LabRouter`, `OperatorComparison`, `src/test/java/.../lab`). Runnable explanations of
Reactor: creation, transformation, filtering, combination, error handling, backpressure,
lifecycle, schedulers, Sinks, Context versus ThreadLocal versus ScopedValue, cancellation and
BlockHound. The `/lab/operators/{strategy}` endpoint compares `flatMap`, `concatMap` and
`switchMap` live.

**Interview question.** *Why simulate partners in-process instead of mocking WebClient?* Mocks
skip the parts that fail in production: connection pools, timeouts, status handling,
serialization and retries. A real HTTP server exercises all of them deterministically.
