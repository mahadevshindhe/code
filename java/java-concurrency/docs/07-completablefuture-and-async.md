# Level 7 – CompletableFuture and Asynchronous Programming

Topics 71–82. Goal: compose asynchronous work without blocking, handle its failures and timeouts, and know when async is the wrong tool.

---

## 71. CompletableFuture basics

`CompletableFuture<T>` (JDK 8) is both a `Future` and a `CompletionStage`: a value that will arrive later, to which you attach the next steps.

```java
CompletableFuture<User> f = CompletableFuture.supplyAsync(() -> repo.find(id), ioExecutor);
CompletableFuture<Void> g = CompletableFuture.runAsync(() -> audit(id), ioExecutor);
CompletableFuture<String> done = CompletableFuture.completedFuture("cached");
CompletableFuture<String> failed = CompletableFuture.failedFuture(new IOException());

// Manual completion: bridge callback APIs
CompletableFuture<Response> p = new CompletableFuture<>();
httpClient.send(req, new Callback() {
    public void onSuccess(Response r) { p.complete(r); }
    public void onError(Throwable t)   { p.completeExceptionally(t); }
});
```

`join()` is like `get()` but throws unchecked `CompletionException`. In a pipeline, call `join`/`get` once at the edge (or never: return the future to a framework that understands it, such as Spring MVC or WebFlux).

---

## 72. Transforming and combining

| Method | Like | Use |
|---|---|---|
| `thenApply(fn)` | `map` | transform the value synchronously |
| `thenCompose(fn)` | `flatMap` | next step is itself async (returns a CF) |
| `thenCombine(other, bifn)` | zip | two **independent** futures, combine both results |
| `thenAccept(consumer)` / `thenRun(runnable)` | | terminal side effect |
| `applyToEither` / `acceptEither` | | whichever of two finishes first |
| `allOf(cfs...)` | | `CF<Void>` completing when all complete |
| `anyOf(cfs...)` | | `CF<Object>` with the first completion, **success or failure** |

```java
CompletableFuture<Order> order = findUser(id).thenCompose(u -> lastOrder(u));   // dependent
CompletableFuture<Integer> points = loyaltyPoints(id);                          // independent: starts now
order.thenCombine(points, Summary::new);                                         // both in parallel
```

Lab 07 `Pipelines.summary` shows all three. The common mistake is `thenApply` with an async function, giving `CF<CF<T>>`: use `thenCompose`.

---

## 73. Which thread runs a stage?

- `thenApply(fn)` (no `Async`): runs on **whichever thread completes the previous stage**, or **on the caller's thread** if it's already complete when you attach it. Non-deterministic.
- `thenApplyAsync(fn)`: submitted to `ForkJoinPool.commonPool()`.
- `thenApplyAsync(fn, executor)`: submitted to your executor.

Rules:
- **Always pass an executor** to `supplyAsync`/`runAsync` for anything that blocks. The common pool has `cores - 1` threads and is shared by the whole JVM (topic 66).
- Use non-async variants only for cheap, non-blocking transforms.
- Be aware that the thread completing a future (an HTTP client's I/O thread, say) will run your non-async callbacks. Heavy work there stalls the client's event loop. Switch with `thenApplyAsync(fn, workerPool)`.

---

## 74. Exception handling

A failure skips the remaining normal stages until a handler:

```java
cf.exceptionally(ex -> fallback)                       // recover: failure → value
  .handle((value, ex) -> ex == null ? value : alt)      // see both: always runs, returns a new value
  .whenComplete((value, ex) -> metrics.record(ex))      // side effect only; passes result/failure through
  .exceptionallyCompose(ex -> retryAsync());            // JDK 12: recover with another async call
```

**Wrapping:** a failure that comes from an *upstream* stage arrives wrapped in `CompletionException` (the real exception is `getCause()`). `get()` throws `ExecutionException`, `join()` throws `CompletionException`. Unwrap before matching on type (Lab 07 `Pipelines`).

**Pitfalls.**
- A chain with no terminal handler and no one calling `join` loses failures silently. End every fire-and-forget chain with `whenComplete` that logs.
- `exceptionally` catches everything, including bugs (NPE). Recover only from expected failures; rethrow the rest.

---

## 75. Timeouts

```java
cf.orTimeout(500, MILLISECONDS);                     // JDK 9: fail with TimeoutException
cf.completeOnTimeout(defaultValue, 500, MILLISECONDS); // JDK 9: complete with a default
cf.get(500, MILLISECONDS);                            // blocking wait with timeout
```

The timeouts are driven by a single shared daemon scheduler thread inside `CompletableFuture`. When the timeout fires, **the underlying task keeps running**: the future is completed, the work is not stopped. If the work holds a scarce resource (a DB connection, a rate-limit token), it keeps holding it. Set timeouts at the source too (HTTP client read timeout, JDBC query timeout), so the resource is actually released.

Lab 07 `BestPriceAggregator` puts a timeout on each vendor call; the test proves the aggregate returns on time while a "hung" vendor is still blocked.

---

## 76. Fan-out / fan-in with allOf

```java
List<CompletableFuture<Quote>> calls = vendors.stream()
        .map(v -> CompletableFuture.supplyAsync(() -> v.quote(sku), io)
                .orTimeout(300, MILLISECONDS)
                .exceptionally(ex -> null))               // one bad vendor ≠ failed request
        .toList();

CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new))
        .thenApply(v -> calls.stream().map(CompletableFuture::join).filter(Objects::nonNull).toList());
```

- `allOf` completes exceptionally if any input does (after all have completed). Decide per call: fail the request, or degrade (`exceptionally` → empty).
- `anyOf` completes with the first result *even if it's a failure*. For "first success", count failures yourself or use `invokeAny` / a structured-concurrency joiner (topic 90).
- Bound the fan-out: 1,000 SKUs × 5 vendors = 5,000 concurrent calls. Use a bounded executor or a semaphore.

---

## 77. Cancellation semantics

`completableFuture.cancel(true)` completes the future with `CancellationException`, and the `mayInterruptIfRunning` flag is **ignored**: the task running `supplyAsync` is *not* interrupted (Lab 07 `cancelDoesNotInterruptTheRunningTask`). Cancellation does propagate *downstream* to dependent stages, not upstream to the source.

If you need real cancellation: check a flag in the task, use `FutureTask` / `ExecutorService.submit` (which does interrupt), or structured concurrency (which cancels subtasks when the scope ends).

---

## 78. Async patterns

- **Scatter-gather**: fan out to N, aggregate (topic 76).
- **Hedged requests**: send a request; if no answer by the p95 latency, send a second to another replica; take the first. Cuts tail latency at the cost of a few % more load. Use `applyToEither` or a structured "any success" joiner.
- **Retry with back-off**: `exceptionallyCompose(ex -> delayedRetry())`, with `CompletableFuture.delayedExecutor(delay, unit, executor)` (JDK 9) for the wait. Cap retries and only retry idempotent operations.
- **Async boundary for slow side effects**: write the order, return 202, then send email asynchronously. Make it durable (outbox) if it must not be lost: an in-memory future dies with the JVM.
- **Memoize the future, not the value**: store `CompletableFuture<V>` in a map so concurrent callers share one in-flight load (Lab 09 `SingleFlightCache`).

---

## 79. The Flow API and reactive streams

`java.util.concurrent.Flow` (JDK 9) standardizes the Reactive Streams interfaces: `Publisher`, `Subscriber`, `Subscription`, `Processor`. The key idea is **back-pressure by demand**: a subscriber calls `subscription.request(n)` and the publisher may send at most n items. A slow consumer thus slows the producer instead of being flooded. `SubmissionPublisher` is the JDK's simple implementation.

```java
try (var pub = new SubmissionPublisher<Event>(executor, 256)) {   // 256-item buffer per subscriber
    pub.subscribe(new Flow.Subscriber<>() {
        Flow.Subscription s;
        public void onSubscribe(Flow.Subscription s) { this.s = s; s.request(1); }
        public void onNext(Event e) { handle(e); s.request(1); }
        public void onError(Throwable t) { log.error("stream failed", t); }
        public void onComplete() { }
    });
    events.forEach(pub::submit);      // submit() blocks when a subscriber's buffer is full
}
```

Applications use a full library (Project Reactor, RxJava, Mutiny, Akka Streams) on top of these interfaces.

---

## 80. CompletableFuture vs reactive vs virtual threads

| | CompletableFuture | Reactor / WebFlux | Virtual threads (blocking style) |
|---|---|---|---|
| Programming model | async callbacks | async streams with operators | plain sequential code |
| Back-pressure | none | built-in | via bounded queues/semaphores |
| Streaming (many items) | poor | excellent | manual |
| Debuggability / stack traces | fragmented | fragmented (needs checkpoint tools) | normal stack traces |
| Learning curve | medium | high | low |
| Library compatibility | any | needs non-blocking drivers (R2DBC, reactive clients) | any blocking library (JDBC) |
| Cancellation | weak (topic 77) | good | interruption, structured concurrency |

**Architect's view.** Since JDK 21, the default for request/response services that mostly wait on I/O should be **virtual threads with blocking code**. Keep reactive for genuine streaming (event pipelines, SSE, WebSocket fan-out, back-pressured Kafka processing) and where you already have a working reactive stack. Use `CompletableFuture` for bounded fan-out inside a request and for integrating callback APIs.

---

## 81. Context propagation across threads

Thread-bound context does **not** follow work into another thread:

| Context | Stored in | Crossing threads |
|---|---|---|
| Logging MDC (SLF4J/Logback) | `ThreadLocal` | lost: copy with `MDC.getCopyOfContextMap()` / `setContextMap` in a wrapper |
| Spring Security `SecurityContext` | `ThreadLocal` (default strategy) | lost: `DelegatingSecurityContextExecutor` |
| Spring `@Transactional` transaction, JPA `EntityManager` | `ThreadLocal` | **lost and must not be shared**: a new thread = no transaction |
| Tracing span (Micrometer Tracing / OpenTelemetry) | `ThreadLocal` / context | `ContextSnapshot` / `Context.taskWrapping(executor)` |
| `ScopedValue` | scope | inherited by `StructuredTaskScope` forks only |

Fix it **once**, at the executor: wrap tasks with a decorator (Spring's `TaskDecorator`, Micrometer's `ContextExecutorService`, `ContextSnapshotFactory`), rather than at every call site.

**Pitfall.** Lazy-loading a JPA entity in an async callback after the transaction ended throws `LazyInitializationException`, or, with open-in-view, uses a connection from another thread. Load everything you need before crossing the boundary and pass plain data (DTOs).

---

## 82. Async anti-patterns

- `supplyAsync(blockingCall)` with no executor → common-pool starvation.
- `.get()` / `.join()` in the middle of a chain → you made it synchronous again and hold a thread.
- Nested `thenApply` returning a future → `CF<CF<T>>`; use `thenCompose`.
- Fire-and-forget without error handling → silent failures.
- Unbounded fan-out → you DDoS your own dependency.
- Timeouts only on the future, not on the I/O → leaked connections and threads.
- Async for CPU-cheap work → overhead with no benefit; thread hops cost microseconds.
- Async everywhere "for scalability" when the bottleneck is a 10-connection DB pool → complexity for nothing (topic 94).
