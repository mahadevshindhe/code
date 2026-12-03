# Spring WebFlux: The Complete Guide (through this codebase)

Every concept this project uses, explained with the same eight headings: **definition**, **why
it is required**, **internal working**, **code example**, **enterprise use case**, **best
practices**, **common mistakes**, and **interview and architecture discussion points**.

Code examples are taken from this repository unless marked *illustrative*. Paths are under
`src/main/java/com/example/reactivecommerce/` unless they start with `src/test`. The bugs
quoted under "common mistakes" are ones this project really hit; the full write-ups are in
[TROUBLESHOOTING.md](../operations/TROUBLESHOOTING.md).

**Part I: Reactor**
1. [Reactive Streams and backpressure](#1-reactive-streams-and-backpressure)
2. [Mono, Flux, and "nothing happens until you subscribe"](#2-mono-flux-and-nothing-happens-until-you-subscribe)
3. [flatMap, concatMap, switchMap](#3-flatmap-concatmap-switchmap)
4. [Combining publishers and scatter-gather](#4-combining-publishers-and-scatter-gather)
5. [Error handling](#5-error-handling)
6. [Schedulers, threads and blocking isolation](#6-schedulers-threads-and-blocking-isolation)
7. [Hot publishers and Sinks](#7-hot-publishers-and-sinks)
8. [Reactor Context and context propagation](#8-reactor-context-and-context-propagation)

**Part II: Spring WebFlux**

9. [Programming models: annotated and functional](#9-programming-models-annotated-and-functional)
10. [WebFilter and the request pipeline](#10-webfilter-and-the-request-pipeline)
11. [Streaming responses: SSE and NDJSON](#11-streaming-responses-sse-and-ndjson)
12. [WebSocket](#12-websocket)
13. [WebClient and resilience](#13-webclient-and-resilience)
14. [Global error handling with ProblemDetail](#14-global-error-handling-with-problemdetail)

**Part III: Reactive data and messaging**

15. [R2DBC and reactive transactions](#15-r2dbc-and-reactive-transactions)
16. [Reactive MongoDB and change streams](#16-reactive-mongodb-and-change-streams)
17. [Reactive Redis: cache and rate limiting](#17-reactive-redis-cache-and-rate-limiting)
18. [Kafka in a reactive application](#18-kafka-in-a-reactive-application)

**Part IV: Cross-cutting**

19. [Reactive security](#19-reactive-security)
20. [Observability](#20-observability)
21. [Testing reactive code](#21-testing-reactive-code)
22. [WebFlux or virtual threads?](#22-webflux-or-virtual-threads)

---

# Part I: Reactor

## 1. Reactive Streams and backpressure

**Definition.** Reactive Streams is a four-interface contract (`Publisher`, `Subscriber`,
`Subscription`, `Processor`), and since Java 9 also `java.util.concurrent.Flow`, for
asynchronous streams with **non-blocking backpressure**: the consumer tells the producer how
many items it can take (`request(n)`), and the producer never sends more.

**Why it is required.** Without demand signalling, a fast producer either floods a slow consumer
(out of memory) or blocks a thread to wait (which defeats non-blocking I/O). Backpressure is
what lets a handful of threads carry thousands of streams safely.

**Internal working.** `subscribe(subscriber)` → the publisher calls `onSubscribe(subscription)` →
the subscriber calls `subscription.request(n)` → the publisher emits at most n `onNext` signals,
then `onComplete` or `onError` (a terminal signal, exactly once). `cancel()` stops the flow. In
WebFlux, Netty's write path is the final subscriber, so demand comes from the TCP socket: a slow
client's full send buffer slows `request(n)` all the way back to the database cursor.

**Code example.** Bounded concurrency is backpressure towards the database: at most
`IMPORT_CONCURRENCY` inserts are in flight, however fast the partner feed streams.

```java
// catalog/application/ProductService.java
return feed.fetch(maxItems)
        .flatMap(item -> create(item.sku(), item.name(), null, item.category(), item.price())
                .thenReturn(true)
                .onErrorResume(ConflictException.class, _ -> Mono.just(false)), IMPORT_CONCURRENCY)
        .reduce(new ImportResult(0, 0), (r, imported) -> imported
                ? new ImportResult(r.imported() + 1, r.skipped())
                : new ImportResult(r.imported(), r.skipped() + 1));
```

**Enterprise use case.** Imports, exports and fan-outs where the source is faster than the sink:
the NDJSON customer export streams rows at the speed the client reads them.

**Best practices.**
- Bound every `flatMap` that touches a shared resource (connection pool, partner API) with its
  concurrency argument.
- Choose an explicit overflow strategy when the source cannot slow down (timers, UI events):
  `onBackpressureDrop`, `onBackpressureLatest` or a bounded `onBackpressureBuffer`. `OutboxRelay`
  drops poll ticks while a batch is still running.

**Common mistakes.**
- `collectList()` on an unbounded source: it turns a stream back into a memory problem.
- `Flux.interval` feeding slow work without an overflow strategy, which ends in `OverflowException`.

**Interview and architecture discussion points.**
- Backpressure stops at process boundaries. HTTP has TCP flow control, Kafka has consumer pull,
  and a message broker in between turns push into pull.
- `request(Long.MAX_VALUE)` (unbounded) is what most operators do by default; real backpressure
  appears at `flatMap(…, n)`, `limitRate` and the network.

## 2. Mono, Flux, and "nothing happens until you subscribe"

**Definition.** `Mono<T>` emits 0 or 1 item, then completes or errors. `Flux<T>` emits 0 to N
items. Both are *cold* by default: each subscription re-runs the pipeline from the source.

**Why it is required.** A method returning `Mono` returns a *description* of work. The framework
decides when to run it (on subscription), which is how WebFlux can compose a whole request
before any I/O starts and cancel it when the client goes away.

**Internal working.** Three phases (see [diagram 3](../architecture/DIAGRAMS.md#3-reactor-execution-model)):
assembly (operators wrap each other, nothing runs), subscription (`subscribe()` travels up the
chain to the source), and execution (data travels down, demand travels up). Operator fusion
merges adjacent operators where it is safe.

**Code example.** `Mono.defer` keeps the database lookup from being assembled (and run) eagerly,
so it only runs on a cache miss:

```java
// catalog/application/ProductService.java
return cache.get(id)
        .onErrorResume(e -> cacheFailure("get", e))
        .switchIfEmpty(Mono.defer(() -> products.findById(id)
                .flatMap(p -> cache.put(p).onErrorResume(e -> cacheFailure("put", e)).thenReturn(p))))
        .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Product", id)));
```

**Enterprise use case.** Every controller and service here returns `Mono`/`Flux`; none calls
`block()` or `subscribe()` (one of the brief's rules).

**Best practices.**
- Wrap eager code in `Mono.fromCallable` / `Mono.defer`, and errors in `Mono.error(() -> …)`
  (a supplier, so the exception isn't built when unused).
- Return `Mono<Void>` for "done" signals; use `then()`, `thenReturn()` and `thenMany()` to sequence.
- Use `Mono.empty()` to mean "absent" and translate it at the boundary (`switchIfEmpty` → 404).

**Common mistakes.**
- `switchIfEmpty(repository.find(...))` without `defer`: the inner call is assembled every time,
  and with some sources it also runs every time.
- Calling `.subscribe()` inside a service ("fire and forget"): the work is detached from the
  request, its errors and context are lost, and nothing waits for it.
- `Mono<Mono<T>>` / `Mono<Flux<T>>` from `map` where `flatMap` was meant.

**Interview and architecture discussion points.**
- Cold versus hot; `cache()`/`share()` to turn cold into hot.
- Why `block()` is fine in a `main` method or test, and forbidden on an event loop
  (BlockHound throws there).

## 3. flatMap, concatMap, switchMap

**Definition.** All three map each element to a publisher and flatten the results.
`flatMap` subscribes to inners concurrently and interleaves their output; `concatMap` runs one
inner at a time, in order; `switchMap` cancels the current inner when a new element arrives.

**Why it is required.** Choosing among them decides concurrency, ordering and cancellation, which
are the three properties that most often cause production bugs in reactive code.

**Internal working.** `flatMap` keeps up to `concurrency` (default 256) inner subscriptions and a
queue per inner. `concatMap` subscribes to the next inner only after the previous completes.
`switchMap` holds one inner and calls `cancel()` on it when the outer emits.

**Code example.** The three side by side, in production code:

```java
// flatMap: concurrent inserts, order irrelevant (ProductService.importFeed, section 1)
// concatMap: Kafka sends must keep per-order order (platform/messaging/OutboxRelay.java)
.concatMap(r -> Mono.fromFuture(() -> send(r))
        .subscribeOn(Schedulers.boundedElastic())
        .publishOn(Schedulers.parallel()) ...)
// switchMap: a new WebSocket subscription message replaces the previous filter
//            (catalog/api/PriceWebSocketHandler.java, section 12)
```

`/lab/operators/{strategy}` (`lab/OperatorComparison`) runs all three on the same input so the
difference in output and timing is visible.

**Enterprise use case.** Parallel enrichment (flatMap), ordered event publishing (concatMap),
search-as-you-type and "latest request wins" subscriptions (switchMap).

**Best practices.** Default to `concatMap` when order matters or the inner touches a contended
resource; use `flatMap` with an explicit concurrency; use `flatMapSequential` when you need
concurrency **and** output order.

**Common mistakes.** Unbounded `flatMap` over a large source against a 20-connection pool; using
`flatMap` for messages that must stay in order.

**Interview and architecture discussion points.** How each behaves on an inner error (all fail
the outer by default; `flatMapDelayError` exists); why `switchMap` is a cancellation tool, not a
mapping tool.

## 4. Combining publishers and scatter-gather

**Definition.** `zip` waits for one item from each source and combines them; `merge`
interleaves as items arrive; `concat` drains sources in order; `collectList`/`reduce` gather a
stream into one value.

**Why it is required.** Service composition, such as calling three partners and combining the
answers, is where reactive code saves the most latency: the calls overlap instead of running
one after another.

**Internal working.** `zip` subscribes to all sources at once and completes when **any** source
completes (an empty source empties the zip). `merge` subscribes to all at once; `concat`
subscribes one after another.

**Code example.** Scatter-gather with a per-branch time budget, where a failure is data:

```java
// shipment/application/ShippingQuoteService.java
return Flux.fromIterable(carrierNames)
        .flatMap(name -> carriers.quote(name, weightGrams)
                .timeout(PER_CARRIER_BUDGET)
                .map(q -> new Outcome(name, q))
                .onErrorResume(e -> {
                    log.info("Carrier {} gave no quote: {}", name, e.toString());
                    return Mono.just(new Outcome(name, null)); // a failure is data here, not an error
                }))
        .collectList()
        .map(outcomes -> new QuoteComparison(...));
```

The SSE endpoints `merge` the data stream with a heartbeat `Flux.interval` (section 11).

**Enterprise use case.** Price comparison, dashboard aggregation, and checkout pages that call
pricing, stock and shipping at once.

**Best practices.** A timeout per branch, `onErrorResume` per branch, and an overall budget
equal to the slowest acceptable branch, not their sum.

**Common mistakes.** `Mono.zip` when one branch is optional: if it errors or is empty, the whole
zip fails or completes empty (`CombinationOperatorsTest` shows `defaultIfEmpty` as the fix).

**Interview and architecture discussion points.** Tail latency of a fan-out is the slowest
branch; hedged requests; partial results as an explicit API contract (`unavailable` carriers).

## 5. Error handling

**Definition.** Errors are terminal signals (`onError`) that travel down the chain like data.
Operators recover (`onErrorResume`, `onErrorReturn`), translate (`onErrorMap`), retry
(`retryWhen`) or observe (`doOnError`).

**Why it is required.** `try/catch` around reactive code catches nothing: the exception happens
later, on another thread. Errors must be handled as part of the pipeline.

**Internal working.** An exception thrown inside an operator's lambda is caught by Reactor and
turned into `onError` downstream, and the upstream is cancelled. After `onError`, the sequence
is over; recovery switches to a *fallback* publisher.

**Code example.** Recover where the business meaning is clear: a conflict on a concurrent
reservation means the reservation already exists, so return it.

```java
// inventory/application/InventoryService.java
return inventory.findReservationByOrder(orderId)
        .switchIfEmpty(Mono.fromCallable(() -> Reservation.create(orderId, lines, clock.instant()))
                .onErrorMap(IllegalArgumentException.class, e -> new BusinessRuleException(e.getMessage()))
                .flatMap(this::reserveNew))
        .onErrorResume(ConflictException.class, _ -> inventory.findReservationByOrder(orderId));
```

Retry only what is transient, with jittered backoff:

```java
// platform/client/PartnerErrors.java
return Retry.backoff(2, Duration.ofMillis(100))
        .maxBackoff(Duration.ofSeconds(1))
        .jitter(0.5)
        .filter(PartnerErrors::isTransient)
        .onRetryExhaustedThrow((spec, signal) -> signal.failure());
```

**Enterprise use case.** Idempotent APIs (duplicate key → return the existing resource),
graceful degradation (cache down → read from the database), partner failures translated into
one exception type.

**Best practices.** Recover close to the cause, translate at adapter boundaries, map to HTTP
in one place (section 14). Filter `onErrorResume` by exception type.

**Common mistakes.**
- A catch-all `onErrorResume(e -> Mono.empty())` hides bugs as "not found".
- Retrying non-idempotent calls or business rejections (a declined card).
- `doOnError(log)` at every layer, so one failure logs five times.

**Interview and architecture discussion points.** Errors versus values (a payment decline is a
value here); why retries belong outside the circuit breaker; `Exceptions.propagate` for checked
exceptions.

## 6. Schedulers, threads and blocking isolation

**Definition.** A `Scheduler` is Reactor's thread-pool abstraction. `parallel()` has one thread
per core for short CPU work; `boundedElastic()` has many threads (10 × cores by default) for
work that occupies a thread. `subscribeOn` chooses where the subscription (and a synchronous
source) runs; `publishOn` moves everything downstream of it.

**Why it is required.** Reactive code runs on whatever thread delivers a signal, often a
driver's event loop. Blocking that thread, or keeping it busy, stalls every connection it serves.

**Internal working.** Without scheduler operators, there is no thread switching at all: a chain
continues on the thread that emitted. Each driver (Reactor Netty HTTP, R2DBC, Lettuce, the
Mongo driver) has its own event loops ([diagram 4](../architecture/DIAGRAMS.md#4-netty-event-loop-architecture)).

**Code example.** CPU-heavy, thread-occupying bcrypt on boundedElastic:

```java
// auth/application/AuthService.java
private Mono<Boolean> verify(String password, String hash) {
    return Mono.fromCallable(() -> passwords.matches(password, hash)).subscribeOn(Schedulers.boundedElastic());
}
```

**Enterprise use case.** Wrapping legacy blocking clients (JDBC, SOAP SDKs, file I/O) in a
reactive application without stalling it.

**Best practices.**
- `Mono.fromCallable(blocking).subscribeOn(boundedElastic())` for each blocking call. Never wrap a
  whole pipeline.
- Hop off a single-threaded driver's I/O thread when the work after it is not trivial
  (`publishOn(parallel())` after Redis calls, section 17).
- Prove there is no blocking with BlockHound in tests (section 21).

**Common mistakes.** All three of these happened in this project:
- **Kafka `send()` deadlock**: the next `send()` ran on the producer I/O thread, where the previous
  future completed, and waited for metadata that only that thread could fetch (60 s stalls).
- **Lettuce thread hog**: the rest of every cached request ran on Redis's single I/O thread under
  load. Nothing blocked, so BlockHound was silent; thread CPU found it.
- `publishOn` placed too low, so the expensive step still ran on the event loop.

**Interview and architecture discussion points.** `subscribeOn` versus `publishOn` placement;
why `parallel()` must never block; why "non-blocking" APIs that return futures can still block
their caller.

## 7. Hot publishers and Sinks

**Definition.** A *hot* publisher emits whether or not anyone listens; late subscribers miss
earlier values. `Sinks` are the safe, programmatic way to push values into a Flux from
imperative code.

**Why it is required.** Live data (price ticks, chat, notifications) is naturally hot: one event,
many listeners, no replay.

**Internal working.** `Sinks.many().multicast().directBestEffort()` delivers each value to every
subscriber with demand and drops it for subscribers without demand, so a slow client can never
block the publisher or other clients. Emission must be serialized: concurrent `emitNext` calls
fail with `FAIL_NON_SERIALIZED` unless a failure handler retries.

**Code example.**

```java
// catalog/application/PriceTicker.java
private final Sinks.Many<PriceChange> sink = Sinks.many().multicast().directBestEffort();

public void publish(PriceChange change) {
    // Sinks require serialized emission. Two request threads emitting at once get
    // FAIL_NON_SERIALIZED; retrying (a very short spin) resolves it. No subscribers: silently dropped.
    sink.emitNext(change, (signal, result) -> result == Sinks.EmitResult.FAIL_NON_SERIALIZED);
}
```

`PriceTickerTest` pins the slow subscriber, the 8-thread publisher and the late subscriber.

**Enterprise use case.** In-process fan-out of live updates to SSE and WebSocket clients.

**Best practices.** Choose the sink flavour deliberately: `directBestEffort` for live ticks,
`replay().limit(n)` when late joiners need recent history, `unicast` for exactly one consumer.

**Common mistakes.**
- A sink is per JVM. With several instances, each client sees only its own instance's events.
  The notification module uses MongoDB change streams for exactly that reason.
- Assuming `unicast().onBackpressureError()` buffers before a subscriber arrives. It fails with
  `FAIL_ZERO_SUBSCRIBER` (a wrong assumption this project's lab test corrected).

**Interview and architecture discussion points.** Sinks versus `Flux.create`; the
cross-instance fan-out options (Redis pub/sub, Kafka, change streams); delivery guarantees of a
live feed versus an event log.

## 8. Reactor Context and context propagation

**Definition.** The Reactor `Context` is an immutable key-value map attached to a
*subscription*, readable by any operator upstream of where it was written. Micrometer's
context-propagation library copies selected values between the Context and ThreadLocals (MDC,
tracing, security).

**Why it is required.** A request hops threads several times, so ThreadLocals lose request
data such as the correlation id, the trace or the authenticated user. The Context travels with
the subscription instead.

**Internal working.** `contextWrite` adds to the Context as the subscription travels **upstream**,
so it affects operators *above* it. With `spring.reactor.context-propagation=auto`, Reactor
restores registered ThreadLocals from the Context around every operator (here,
`CorrelationIdThreadLocalAccessor` for the MDC key).

**Code example.**

```java
// platform/web/CorrelationIdWebFilter.java
return chain.filter(exchange)
        .contextWrite(ctx -> ctx.put(CorrelationId.CONTEXT_KEY, correlationId));
```

Kafka listeners do the reverse: they capture the current observation on the listener thread and
`contextWrite` it, so spans created inside the reactive handler have the right parent
(`MessageListenerSupport`).

**Enterprise use case.** Correlation ids in every log line, distributed tracing across thread
hops, multi-tenant ids.

**Best practices.** Write the Context once at the edge (a WebFilter); read it with
`Mono.deferContextual`; register ThreadLocal accessors instead of copying values manually.

**Common mistakes.** Putting `contextWrite` *above* the operators that need it; reading a
ThreadLocal directly in reactive code; storing mutable objects in the Context.

**Interview and architecture discussion points.** ThreadLocal vs Reactor Context vs Java's
`ScopedValue` (`lab/AdvancedReactorTest` shows all three). ScopedValue binds a value to a
call stack on one thread, so it cannot follow an async chain.

---

# Part II: Spring WebFlux

## 9. Programming models: annotated and functional

**Definition.** WebFlux supports `@RestController` methods, and functional `RouterFunction` +
`HandlerFunction` routing. Both run on the same `DispatcherHandler`.

**Why it is required.** Annotations suit resource-oriented CRUD; functions suit composed routing
with shared predicates and filters, with no reflection. This codebase uses both (ADR-012).

**Internal working.** `RouterFunctionMapping` and `RequestMappingHandlerMapping` are both
`HandlerMapping`s, tried in order ([diagram 2](../architecture/DIAGRAMS.md#2-webflux-request-processing-flow)).
In a router, the first matching route wins.

**Code example.**

```java
// catalog/api/ProductRouter.java
return RouterFunctions.route()
        .path("/api/v1/products", products -> products
                .GET("/price-changes", accept(MediaType.TEXT_EVENT_STREAM), handler::priceChanges)
                .nest(accept(MediaType.APPLICATION_JSON), json -> json
                        .GET("", handler::list)
                        .GET("/{id}", handler::get)
                        .POST("", contentType(MediaType.APPLICATION_JSON), handler::create)
                        ...)
                .filter(slowRequestLogger()))
        .build();
```

**Enterprise use case.** Annotated controllers for most teams' CRUD; functional routes for
gateways, generated routes and tightly controlled APIs.

**Best practices.** Declare specific routes before patterns (`/price-changes` before `/{id}`).
Validate explicitly in handlers (`RequestValidator`), because `@Valid` does not apply to
`ServerRequest`. Document functional routes with `@RouterOperations`: springdoc cannot infer
them.

**Common mistakes.** The functional catalogue routes were missing from Swagger until they were
annotated (now pinned by `ApplicationIT#apiDocsDescribeTheFunctionalCatalogRoutes`). Also,
`@RestControllerAdvice` does not cover functional routes (section 14).

**Interview and architecture discussion points.** Testability (`ProductRouterTest` binds the
router alone); consistency of cross-cutting concerns across both models.

## 10. WebFilter and the request pipeline

**Definition.** A `WebFilter` intercepts every exchange before handler mapping, the reactive
counterpart of a servlet `Filter`. A `HandlerFilterFunction` is the route-scoped functional
version.

**Why it is required.** Correlation ids, security, CORS and rate limiting apply to all endpoints,
whichever programming model serves them.

**Internal working.** Filters form a chain ordered by `@Order`; each returns
`chain.filter(exchange)` (optionally decorated). Spring Security's `SecurityWebFilterChain` is a
filter in this chain.

**Code example.** Section 8 (`CorrelationIdWebFilter`, `HIGHEST_PRECEDENCE`) and the
route-scoped `slowRequestLogger` in `ProductRouter`.

**Enterprise use case.** Edge concerns without a separate gateway (ADR-007).

**Best practices.** Validate anything from headers before logging or echoing it (the correlation
id is length- and charset-checked, `CorrelationIdWebFilterTest`). Keep filters non-blocking.

**Common mistakes.** Mutating a shared object instead of `exchange.mutate()`; forgetting that
the work after `chain.filter` runs after the handler's publisher is *assembled*, not after the
response is written (use `doFinally` for that).

**Interview and architecture discussion points.** WebFilter versus gateway filters; filter order
with Security (`SecurityWebFiltersOrder`).

## 11. Streaming responses: SSE and NDJSON

**Definition.** Server-Sent Events (`text/event-stream`) push named events over one HTTP
response; NDJSON (`application/x-ndjson`) writes one JSON document per line. With WebFlux both are
just a `Flux` return value.

**Why it is required.** Live updates and large exports without polling or buffering whole results.

**Internal working.** The encoder writes and flushes each element as it arrives. When the client
disconnects, Netty cancels the subscription, which stops the source (the sink subscriber and the
heartbeat interval are both disposed).

**Code example.**

```java
// notification/NotificationController.java
return Flux.merge(
        notifications.live(CurrentUser.customerId(jwt))
                .map(n -> ServerSentEvent.builder(n).event(n.type()).id(n.eventId().toString()).build()),
        Flux.interval(Duration.ofSeconds(15)).map(_ -> ServerSentEvent.<Notification>builder().comment("heartbeat").build()));
```

**Enterprise use case.** Order-status updates, live prices, back-office exports
(`GET /customers/export`, NDJSON).

**Best practices.** Heartbeats so proxies keep idle streams open; event ids so clients can resume;
filter per user on the server.

**Common mistakes.** Expecting a problem+json body after the stream has started: the response is
already committed. Unbounded per-client buffering.

**Interview and architecture discussion points.** SSE vs WebSocket vs long polling; connection
limits per instance; resuming with `Last-Event-ID`.

## 12. WebSocket

**Definition.** A full-duplex connection. In WebFlux a `WebSocketHandler` gets a session with
`receive()` (inbound Flux) and `send(Publisher)`.

**Why it is required.** Clients that change what they subscribe to mid-connection
(`{"productIds":[...]}`) need a channel in both directions.

**Internal working.** `handle()` returns a `Mono<Void>` whose completion closes the session.
Cancelling the inbound Flux is treated by Reactor Netty as the client leaving.

**Code example.**

```java
// catalog/api/PriceWebSocketHandler.java
Flux<WebSocketMessage> outbound = session.receive()
        .map(WebSocketMessage::getPayloadAsText)
        .switchMap(text -> Mono.fromCallable(() -> parse(text))
                .flatMapMany(ids -> products.priceChanges()
                        .filter(change -> ids.isEmpty() || ids.contains(change.productId()))
                        .map(change -> session.textMessage(json.writeValueAsString(PriceChangeResponse.from(change)))))
                .onErrorResume(ProtocolViolation.class,
                        e -> session.close(e.status.withReason(e.getMessage())).thenMany(Flux.empty())))
        .takeUntilOther(session.closeStatus());
return session.send(outbound);
```

**Enterprise use case.** Trading screens, collaborative editing, live dashboards with
per-client filters.

**Best practices.** Limit message size and subscription size; send close codes for protocol
errors (1007/1008); end the outbound when the session closes (`takeUntilOther`).

**Common mistakes.** Parsing in a `map` on the main stream: the error cancels the inbound and the
connection drops with 1006 instead of the chosen close code. Parse inside the `switchMap` inner.
Also, authentication is harder: browsers cannot set headers on the handshake (blueprint risk).

**Interview and architecture discussion points.** Scaling sticky connections; fan-out across
instances; WebSocket vs SSE trade-offs.

## 13. WebClient and resilience

**Definition.** `WebClient` is the non-blocking HTTP client on Reactor Netty. Resilience4j's
reactive operators add circuit breakers, bulkheads and more as `transformDeferred` steps.

**Why it is required.** Partner calls are the most common source of latency and failure.
Without limits, one slow partner holds connections and memory until the whole app degrades.

**Internal working.** Each client has a connection pool and timeouts (connect, response).
The operator chain (innermost first) is: call → bulkhead → timeout → circuit breaker → retry →
translate ([diagram 6](../architecture/DIAGRAMS.md#6-webclient-partner-communication)).

**Code example.** See `payment/infrastructure/PaymentGatewayClient` and `PartnerErrors` above.
`PaymentResilienceScenarioTest` runs each failure mode against the real simulator over HTTP.

**Enterprise use case.** Payment, carrier and warehouse integrations; any synchronous
service-to-service call.

**Best practices.** One `WebClient` (and pool) per partner (`PartnerWebClientFactory`); a
timeout per attempt; retry only idempotent calls (an idempotency key makes POST idempotent);
treat business rejections as values.

**Common mistakes.** Retrying inside the breaker (one failure counted as one, while three were
sent); retrying rejections from an open circuit or a full bulkhead; `WebClient.create()` per call
(a new pool each time).

**Interview and architecture discussion points.** Retry storms and jitter; breaker thresholds and
the minimum number of calls; bulkhead versus rate limiter; HTTP interface clients
(`@HttpExchange`) as a typed alternative.

## 14. Global error handling with ProblemDetail

**Definition.** RFC 9457 defines `application/problem+json`. Spring's `ProblemDetail` models it.
A `WebExceptionHandler` turns any error signal into a response.

**Why it is required.** One error format for clients, whichever layer failed.

**Internal working.** `GlobalErrorWebExceptionHandler` runs at order -2, before Boot's default
handler. It uses a pattern-matching `switch` over the sealed `ApplicationException` hierarchy,
plus framework exceptions, and adds `errorCode`, `correlationId`, `traceId` and validation errors.

**Code example.** `platform/error/GlobalErrorWebExceptionHandler.toProblem`. Its behaviour is
pinned by `GlobalErrorWebExceptionHandlerTest`.

**Enterprise use case.** Clients that branch on `errorCode`, and support that finds the request
from `correlationId`.

**Best practices.** Generic details for 5xx (no stack traces or SQL); log 5xx at ERROR and 4xx at
DEBUG; `Retry-After` for 429; make security's 401/403 use the same format.

**Common mistakes.** Relying on `@RestControllerAdvice` (it misses filters and functional
routes); leaking exception messages from drivers.

**Interview and architecture discussion points.** Sealed hierarchies make the HTTP mapping
exhaustive at compile time; error codes are an API versioning concern.

---

# Part III: Reactive data and messaging

## 15. R2DBC and reactive transactions

**Definition.** R2DBC is the reactive SQL driver SPI. Spring Data R2DBC adds repositories,
`R2dbcEntityTemplate` and `DatabaseClient`. `TransactionalOperator` (or `@Transactional` on
reactive methods) manages transactions.

**Why it is required.** JDBC blocks a thread per query; R2DBC lets the same few threads wait on
many queries.

**Internal working.** A transaction is bound to the **subscription** via the Reactor Context, not
to a thread. The pool (`r2dbc-pool`) hands out connections asynchronously; waiters queue without
holding threads ([diagram 5](../architecture/DIAGRAMS.md#5-reactive-database-communication)).

**Code example.** Keyset pagination in plain SQL:

```sql
-- order/infrastructure/persistence/R2dbcOrderRepository.java
AND (CAST(:before AS timestamptz) IS NULL OR (created_at, id) < (:before, :beforeId))
ORDER BY created_at DESC, id DESC
```

Overselling is prevented by a conditional update rather than a lock (Inventory in the
[module guide](../modules/MODULE_GUIDE.md#inventory)).

**Enterprise use case.** Order, stock and payment records that need ACID guarantees in a
non-blocking service.

**Best practices.** Keep transactions short, with no partner calls inside them; use conditional
SQL for concurrency; use `insert` for app-assigned ids; set an acquire timeout on the pool.

**Common mistakes.**
- Spring Data `save()` with an app-assigned id issues an UPDATE (nothing inserted).
- Writing compensation into a transaction a failed participant already marked rollback-only.
- A pool too small for the concurrency the app accepts, so queues form at the pool.

**Interview and architecture discussion points.** No lazy loading or JPA-style relationships in
R2DBC (an advantage and a cost); Flyway still runs over JDBC at startup; isolation levels and
`FOR UPDATE SKIP LOCKED` for work queues.

## 16. Reactive MongoDB and change streams

**Definition.** The reactive Mongo driver with `ReactiveMongoTemplate`. Change streams push
inserts, updates and deletes to subscribers. They need a replica set.

**Why it is required.** Document-shaped, append-heavy data (reviews, notifications) and live
feeds that must work across instances.

**Internal working.** A change stream is a tailable cursor on the oplog. The `$match` filter runs
on the server, so each client receives only its own documents.

**Code example.**

```java
// notification/NotificationService.java
return mongo.changeStream(Notification.class)
        .watchCollection("notifications")
        .filter(where("operationType").is("insert").and("fullDocument.customerId").is(customerId))
        ...
```

Ratings use an aggregation pipeline (`$match`, `$group`) so the database computes averages
(`MongoReviewRepository`).

**Enterprise use case.** Per-user live feeds, audit trails, event-driven cache invalidation.

**Best practices.** `uuidRepresentation=standard`; idempotency through unique indexes
(duplicate key = redelivery); truncate `Instant` to milliseconds.

**Common mistakes.** A standalone Mongo (change streams fail); filtering per user in the
application, or worse, on the client.

**Interview and architecture discussion points.** Change streams versus Kafka for fan-out;
resume tokens; polyglot persistence and the consistency between stores.

## 17. Reactive Redis: cache and rate limiting

**Definition.** Spring Data Redis reactive API on Lettuce: one multiplexed, non-blocking
connection per client.

**Why it is required.** Shared, fast state across instances: cache entries and rate-limit counters.

**Internal working.** All commands share one connection and one I/O thread, and results are
emitted on that thread. A Lua script runs atomically on the server.

**Code example.** Cache-aside with degradation is in section 2. The rate limiter is a Lua
script doing INCR, a PEXPIRE on the first hit, then returning `{count, PTTL}`, with a 200 ms
timeout, fail-open, and `publishOn(parallel())` after the call (`platform/ratelimit/RedisRateLimiter`).

**Enterprise use case.** Read-through caches, login brute-force protection, distributed counters.

**Best practices.** Short timeouts with a fallback (a cache must never fail a request); evict
after the database write; hop off the Lettuce thread.

**Common mistakes.** Doing the rest of the request on `lettuce-*`. In this project's load test
one thread carried every cached request, Redis calls timed out, reads fell back to Postgres and
the pool queued over 100 waiters. `ProductApiIT#cachedReadsNeverContinueOnTheRedisIoThread`
pins the fix.

**Interview and architecture discussion points.** Fixed-window vs sliding-window vs token
bucket; fail open vs fail closed; cache stampede protection.

## 18. Kafka in a reactive application

**Definition.** spring-kafka's `KafkaTemplate` and `@KafkaListener`, bridged to Reactor:
listeners return `Mono<Void>` (async acknowledgement), and sends are wrapped with
`Mono.fromFuture`. A transactional outbox decouples database writes from publishing.

**Why it is required.** The saga advances only through messages, so they must never be lost or
published for a rolled-back change.

**Internal working.** Kafka clients use their own poll and I/O threads (not event loops). A
`Mono`-returning listener commits the offset when the Mono completes; failures go through
`DefaultErrorHandler` (retry with backoff, then `.DLT`).
[Diagrams 8 and 10](../architecture/DIAGRAMS.md#8-kafka-event-driven-architecture) show the topology and the outbox.

**Code example.**

```java
// inventory/infrastructure/messaging/InventoryCommandListener.java
@KafkaListener(id = CONSUMER, groupId = CONSUMER, topics = Topics.INVENTORY_COMMANDS)
Mono<Void> onCommand(ConsumerRecord<String, String> record) {
    return support.handle(CONSUMER, record, this::dispatch);
}
```

**Enterprise use case.** Sagas, event-carried state transfer, integration with other teams'
services.

**Best practices.** Outbox for every publish; idempotent consumers (`processed_events`); key by
aggregate id for per-entity ordering; sealed message types with an exhaustive topic `switch`;
carry `traceparent` across the outbox.

**Common mistakes.** Calling `send()` from the producer's own I/O thread (a 60 s self-deadlock);
publishing in the same method as the database write without an outbox (dual write); assuming
exactly-once delivery.

**Interview and architecture discussion points.** spring-kafka bridged versus reactor-kafka (the
latter is no longer maintained); outbox polling versus CDC (Debezium); ordering with several
relay instances.

---

# Part IV: Cross-cutting

## 19. Reactive security

**Definition.** Spring Security's `SecurityWebFilterChain` with `ServerHttpSecurity`, a reactive
JWT resource server, and `@PreAuthorize` on reactive methods (`@EnableReactiveMethodSecurity`).

**Why it is required.** The `SecurityContext` must live in the Reactor Context, not a
ThreadLocal, because requests hop threads.

**Internal working.** The bearer token is decoded and verified (`NimbusReactiveJwtDecoder`: RS256
signature, issuer, expiry), converted to an `Authentication` with roles, and written to the
Context. Path rules are checked, then method rules ([diagram 7](../architecture/DIAGRAMS.md#7-reactive-security-filter-chain)).

**Code example.**

```java
// platform/security/SecurityConfiguration.java
.pathMatchers(POST, "/api/v1/auth/token", "/api/v1/auth/signup").permitAll()
.pathMatchers(GET, "/api/v1/products", "/api/v1/products/**", "/api/v1/reviews/live", "/ws/prices").permitAll()
.pathMatchers(POST, "/api/v1/orders").hasRole(CUSTOMER)
.pathMatchers("/actuator/**", "/lab/**").hasRole(ADMIN)
.anyExchange().authenticated())
```

**Enterprise use case.** Stateless APIs behind any OAuth2 issuer: swap the in-app issuer for an
external JWKS and nothing else changes.

**Best practices.** Deny by default (`anyExchange().authenticated()`); object-level checks for
IDs in paths; bcrypt off the event loop; rate-limit login before hashing; keys from the
environment only.

**Common mistakes.** Using `SecurityContextHolder` in reactive code (use
`ReactiveSecurityContextHolder` or `@AuthenticationPrincipal`); path rules as the only
authorization (IDOR); different responses for unknown user and wrong password.

**Interview and architecture discussion points.** Token lifetime versus revocation; JWKS key
rotation; where a gateway adds value.

## 20. Observability

**Definition.** Micrometer Observation produces metrics and traces from one instrumentation
point. Tracing goes through the OpenTelemetry bridge, and everything is exported over OTLP.

**Why it is required.** Thread dumps and stack traces explain little in reactive code. Metrics,
traces and correlated logs are how you see a request that hopped across six threads and two
Kafka topics.

**Internal working.** Framework instrumentation covers HTTP server and client, R2DBC, Kafka,
Mongo and Redis. `tap(Micrometer.observation(registry))` instruments a custom chain. Context
propagation keeps the current span across threads, and the outbox carries `traceparent`
across Kafka ([diagram 12](../architecture/DIAGRAMS.md#12-production-observability-architecture)).

**Code example.** `OrderService.place` ends with
`.name("commerce.order.place").tap(Micrometer.observation(observations))`. Saga outcome counters
are recorded in `doOnSuccess`, after the transaction commits, so a rollback cannot count an
order twice (`OrderFlowIT#sagaOutcomesAreCountedOnceWithBoundedTags`).

**Enterprise use case.** SLOs per route, business KPIs (confirmed versus cancelled orders and
where they failed), end-to-end traces for support.

**Best practices.** Bounded tag values; gauges backed by values refreshed in the background, not
queries at scrape time (`OutboxMaintenance`); alert on age-type signals; base time unit seconds.

**Common mistakes.** Ids as tags (cardinality explosion); counting inside a transaction that may
roll back; losing the trace at an async hop.

**Interview and architecture discussion points.** Push (OTLP) versus pull (Prometheus);
exemplars; sampling strategy; liveness versus readiness.

## 21. Testing reactive code

**Definition.** `StepVerifier` subscribes and asserts signals; virtual time skips delays;
`WebTestClient` drives the app over HTTP; Testcontainers provides real dependencies; BlockHound
fails tests that block a non-blocking thread.

**Why it is required.** Reactive bugs are about timing, cancellation and threads, which plain
assertions on return values never see.

**Internal working.** `StepVerifier.withVirtualTime` replaces Reactor's time-based schedulers
with a virtual clock that `thenAwait` advances. BlockHound instruments JDK blocking methods and
throws `BlockingOperationError` when they run on a thread marked non-blocking.

**Code example.**

```java
// src/test/.../lab/AdvancedReactorTest.java
StepVerifier.withVirtualTime(() -> Mono.never().doOnCancel(() -> cancelled.set(true)).timeout(Duration.ofSeconds(2)))
        .thenAwait(Duration.ofSeconds(2))
        .expectError(java.util.concurrent.TimeoutException.class)
        .verify(Duration.ofSeconds(1));
assertThat(cancelled).isTrue();
```

**Enterprise use case.** Race tests (10 concurrent duplicate orders → one order), resilience
scenarios, end-to-end saga tests against real Kafka.

**Best practices.** Always pass a timeout to `verify`; mutation-check concurrency tests by
breaking the code once and watching the test fail; one shared Spring context and container set
for all ITs; a canary test proving BlockHound is active.

**Common mistakes.** `BlockHound.builder().install()` checks nothing (it skips the Reactor
integration); blanket allow-lists; asserting with `block()` in loops that hide timing.

**Interview and architecture discussion points.** The test pyramid for reactive services;
determinism with virtual time; why simulators over HTTP beat mocking WebClient.

## 22. WebFlux or virtual threads?

**Definition.** Java 21+ virtual threads make blocking cheap: thousands of blocked virtual
threads cost little. WebFlux avoids blocking altogether.

**Why it is required.** Choosing the concurrency model is the first architecture decision for a
new service.

**Internal working.** A virtual thread unmounts from its carrier while blocked on I/O. Reactor
never blocks, and backpressure and cancellation are part of the model.

**Code example.** ADR-011: virtual threads are not used for the event loop.
`reactor.schedulers.defaultBoundedElasticOnVirtualThreads=true` is the documented opt-in for
blocking isolation.

**Enterprise use case.** Virtual threads (Spring MVC) for request/response services on blocking
libraries (JDBC, JPA). WebFlux for streaming, fan-out, backpressure, many long-lived
connections (SSE, WebSocket) and composition-heavy integration.

**Best practices.** Pick one model per service; isolate the other explicitly where needed.

**Common mistakes.** Choosing WebFlux for a CRUD service on blocking drivers (all cost, no
benefit); assuming virtual threads give backpressure or cancellation.

**Interview and architecture discussion points.** Team skills and debuggability; structured
concurrency versus reactive composition; what this project would look like on MVC with
virtual threads (simpler controllers, and the same outbox, saga and resilience design).
