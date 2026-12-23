# Reactive Programming with WebFlux

> Status: DONE. Notes only, no runnable code.

## 1. Concept

In **reactive programming** you describe a pipeline of asynchronous steps. A few threads run it, reacting when data arrives instead of waiting for it.

| Term | Meaning |
|---|---|
| **`Mono<T>`** | A pipeline that gives 0 or 1 value |
| **`Flux<T>`** | A pipeline that gives 0 to many values |
| **Event loop** | A thread that handles events for many connections, and must never block |
| **Backpressure** | The consumer tells the producer how much it can take |
| **Subscribe** | Starts the pipeline. Nothing happens before that |

```mermaid
flowchart LR
    subgraph MVC["Spring MVC: thread per request"]
        R1["1,000 waiting requests"] --> T1["1,000 threads<br/>platform or virtual"]
    end
    subgraph WF["WebFlux: event loop"]
        R2["1,000 waiting requests"] --> T2["a few Netty threads,<br/>about one per core"]
    end
```

**Spring WebFlux** is Spring's reactive web framework. It uses Project Reactor and runs on Netty by default.

## 2. Why It Matters for an Architect

- **It is an all-or-nothing choice per service.** One blocking library in the request path removes the benefit and can freeze the service.
- **It costs people, not only machines.** Debugging, testing and hiring are all harder.
- **Virtual threads changed the answer.** "We need more concurrent I/O" alone no longer justifies WebFlux.
- **It is still the right tool for some problems:** streaming, long-lived connections, gateways and flow control across a network.

## 3. Backpressure

Without it, a fast producer fills the consumer's memory. In Reactive Streams, the consumer asks for items with `request(n)`:

```mermaid
sequenceDiagram
    participant S as Subscriber (slow)
    participant P as Publisher (fast)
    S->>P: subscribe
    P-->>S: onSubscribe
    S->>P: request(100)
    P-->>S: onNext, up to 100 items
    Note over P: sends no more until asked
    S->>P: request(75)
    P-->>S: onNext, up to 75 items
    P-->>S: onComplete
```

Those numbers are real: `Flux.range(1, 1000).limitRate(100)` asks for 100 first, then refills by 75 each time a batch of 75 has been used.

Some sources cannot slow down: clocks, sensors, market prices. You must then choose what to lose:

| Strategy | Operator | Fits |
|---|---|---|
| Keep the newest | `onBackpressureLatest()` | Prices, positions |
| Drop new items | `onBackpressureDrop()` | Metrics, samples |
| Buffer with a limit | `onBackpressureBuffer(1000)` | Short bursts |
| Fail | `onBackpressureError()`, and the default of `Flux.interval` | When loss must be noticed |

For example, `Flux.interval` with a slow consumer ends in an `OverflowException` ("Could not emit tick ... due to lack of requests"), not in silent loss.

Backpressure works **inside a process and over one TCP connection**. Between services with a broker, consumer lag has that role. See [Kafka](../../06-messaging-and-streaming/kafka).

## 4. Scenario: The Blocked Event Loop

A developer adds one JDBC call to a WebFlux handler. Tests pass. In production the service freezes, including endpoints that never touch the database.

100 calls of 100 ms each, on 4 threads:

| Style | Total time |
|---|---|
| Non-blocking wait (`Mono.delay`) | about **0.15 s** |
| Blocking wait (`Thread.sleep`) | about **2.7 s** |

```mermaid
flowchart LR
    subgraph Good["Non-blocking"]
        G1["loop thread"] --> G2["start DB call,<br/>move on"] --> G3["serve other<br/>connections"] --> G4["handle result<br/>when it arrives"]
    end
    subgraph Bad["Blocking"]
        B1["loop thread"] --> B2["wait for JDBC"] --> B3["every connection on<br/>this thread waits"]
    end
```

If you cannot avoid a blocking library, move it to a scheduler made for it:

```java
Mono<Product> load(String id) {
    return Mono.fromCallable(() -> legacyDao.findById(id))    // JDBC: blocks
            .subscribeOn(Schedulers.boundedElastic());        // so move it off the event loop
}
```

`boundedElastic` allows 10 threads per CPU core by default, so you are back to a thread pool with a limit. If *most* calls need it, the service should not be reactive. **BlockHound** detects blocking calls in tests.

## 5. Scenario: Aggregating Three Services

A page needs product, price and reviews. Reviews are optional.

```mermaid
flowchart LR
    C["GET /pages/42"] --> Z{{"Mono.zip"}}
    Z --> P["product<br/>500 ms, 1 retry"]
    Z --> PR["price<br/>500 ms, 1 retry"]
    Z --> RV["reviews<br/>300 ms, else empty list"]
    P --> M["ProductPage"]
    PR --> M
    RV --> M
```

```java
@GetMapping("/pages/{id}")
Mono<ProductPage> page(@PathVariable String id) {
    Mono<Product> product = get("/products/{id}", id, Product.class);
    Mono<Price> price = get("/prices/{id}", id, Price.class);
    Mono<List<Review>> reviews = client.get().uri("/reviews/{id}", id)
            .retrieve().bodyToFlux(Review.class).collectList()
            .timeout(Duration.ofMillis(300))
            .onErrorReturn(List.of());                        // optional data: degrade
    return Mono.zip(product, price, reviews)                  // subscribes to all three at once
            .map(t -> new ProductPage(t.getT1(), t.getT2(), t.getT3()));
}

private <T> Mono<T> get(String uri, String id, Class<T> type) {
    return client.get().uri(uri, id).retrieve().bodyToMono(type)
            .timeout(Duration.ofMillis(500))
            .retryWhen(Retry.backoff(1, Duration.ofMillis(100)).jitter(0.5));
}
```

Parallelism, timeouts, retry and fallback take a few lines, and an error cancels the remaining calls. Two warnings:

- If one source is **empty**, `zip` completes empty, and the client gets a 200 with no body. Use `switchIfEmpty` to turn a missing product into a 404.
- This retry repeats on *every* error, including 4xx. Add `.filter(...)` in real code. See [Retry, Timeout and Bulkhead](../../09-microservices-patterns/retry-timeout-bulkhead).

> **Code:** The blocking equivalent is [`FanOutClient`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/fanout/FanOutClient.java). Comparing the two is the quickest way to judge which style your team wants to maintain.

## 6. Scenario: Streaming Live Prices

10,000 browsers watch prices that change ten times per second. This suits WebFlux: long-lived, mostly idle connections, and clients of different speeds.

```java
@GetMapping(value = "/prices/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
Flux<Price> stream() {
    return prices.updates()
            .onBackpressureLatest();        // slow client: keep only the newest price
}
```

A slow phone gets fewer, newer prices, and memory use stays flat. `updates()` should be a *shared* (hot) source, or each browser starts its own upstream subscription.

> **Code:** [`SseServer`](../../02-networking-and-apis/websockets-and-sse/src/main/java/com/sysdesign/realtime/sse/SseServer.java) serves Server-Sent Events with virtual threads instead. The protocol is covered in [WebSockets and SSE](../../02-networking-and-apis/websockets-and-sse).

## 7. Scenario: Should This Service Be Reactive?

| Service | Recommendation | Reason |
|---|---|---|
| CRUD with JPA | MVC + virtual threads | JDBC and Hibernate block |
| Aggregator calling 5 REST services | MVC + virtual threads | Fan-out alone does not need Reactor |
| API gateway | Either | Spring Cloud Gateway comes in both variants |
| Live feed for 50,000 clients | WebFlux | Streaming with backpressure |
| Streaming large files or LLM tokens through a service | WebFlux, or MVC streaming | Flow control matters if clients are slow |
| CPU-heavy pricing engine | Neither helps | The limit is CPU |

You can use `WebClient` in an MVC service. Adopting the client does not require a reactive server. For ordinary calls in MVC, prefer `RestClient`.

## 8. Trade-offs

| Decision | WebFlux | MVC + virtual threads |
|---|---|---|
| Concurrent I/O | Excellent | Excellent |
| Memory per waiting request | Lowest | Low |
| Backpressure | Built in | You add semaphores and bounded queues |
| Code style | Pipelines of operators | Ordinary Java |
| Stack traces, debugger | Hard to follow | Normal |
| Database | R2DBC, reactive MongoDB and Redis drivers | JDBC, JPA, everything |
| Context (tenant, trace ID) | Reactor `Context` | `ThreadLocal` or `ScopedValue` |
| Typical failure | Blocked event loop | Overloaded dependency |

## 9. Anti-patterns

- **Blocking on the event loop:** JDBC, `RestTemplate`, `Thread.sleep`, `block()`, slow synchronous logging.
- **Forgetting to return or subscribe.** `repository.save(x);` on a line of its own does nothing.
- **Calling `subscribe()` inside a handler.** The work leaves the request: no errors, no cancellation, no context.
- **WebFlux in front of JPA.**
- **`flatMap` without a concurrency limit on a large `Flux`.** The default is 256 parallel calls. Use `flatMap(fn, 10)`.
- **`collectList()` on an unbounded stream.** It throws away the benefit and the heap.
- **Relying on `ThreadLocal`.** A request moves between threads. MDC and security context need Reactor's context.
- **Going reactive "for performance" without a load test.**

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Server | `spring-boot-starter-webflux` (Netty) |
| Timeouts for all clients | `spring.http.clients.connect-timeout`, `spring.http.clients.read-timeout` |
| Propagate trace IDs and MDC | `spring.reactor.context-propagation: auto` (the default is `limited`) |
| Readable stack traces | `spring.reactor.debug-agent.enabled` (on by default, needs `reactor-tools`), `checkpoint("name")` |
| Limit request bodies in memory | `spring.http.codecs.max-in-memory-size` |
| Find blocking calls | BlockHound in tests |
| Test pipelines | `StepVerifier` from `reactor-test` |

Virtual time tests a three-hour stream in milliseconds:

```java
@Test
void emitsEveryHour() {
    StepVerifier.withVirtualTime(() -> Flux.interval(Duration.ofHours(1)).take(3))
            .expectSubscription()
            .thenAwait(Duration.ofHours(3))
            .expectNext(0L, 1L, 2L)
            .verifyComplete();
}
```

Context travels from the subscriber *up* the pipeline, so `contextWrite` goes **below** the operators that read it:

```java
Mono.deferContextual(ctx -> Mono.just("tenant=" + ctx.get("tenant")))
    .contextWrite(ctx -> ctx.put("tenant", "acme"));
```

## 11. Design Checklist

- [ ] A written reason says why virtual threads are not enough
- [ ] Every driver and client in the request path is non-blocking
- [ ] BlockHound runs in the test suite
- [ ] Unavoidable blocking calls run on `boundedElastic`, and are few
- [ ] Every remote call has a timeout
- [ ] `flatMap` has an explicit concurrency limit where the source is large
- [ ] Sources that cannot slow down have a chosen overflow strategy
- [ ] Trace IDs, MDC and security context are propagated and tested
- [ ] Empty results are handled, not returned as 200
- [ ] The team can debug a Reactor pipeline in production

---

## 12. Interview Questions

1. **What problem does WebFlux solve?**
   Many concurrent, mostly waiting connections on few threads, with backpressure between producer and consumer.

2. **Is WebFlux faster than MVC?**
   Not for a single request. It uses fewer resources per waiting request, which helps only when waiting dominates.

3. **WebFlux or virtual threads?**
   Virtual threads for request-response services, especially with JDBC. WebFlux for streaming, backpressure, or a team already working with Reactor.

4. **What happens if you block the event loop?**
   All connections on that thread stop. With one thread per core, a few blocked calls can freeze the service.

5. **What is backpressure?**
   The consumer controls the rate by requesting items. If the source cannot slow down, you choose to buffer, drop, keep the latest or fail.

6. **`map` vs `flatMap`?**
   `map` is a synchronous change of one value. `flatMap` starts an asynchronous publisher per value and merges results, without keeping order. `concatMap` keeps it.

7. **`subscribeOn` vs `publishOn`?**
   `subscribeOn` sets the thread where the source starts, wherever it appears. `publishOn` switches threads for the operators after it.

8. **How do you migrate an MVC service to WebFlux?**
   First check that you need to. If so, begin at the edges with a streaming endpoint or `WebClient`, and move only services whose data access is reactive.

---

## 13. References

- Reactive Streams specification (reactive-streams.org)
- Project Reactor reference guide (projectreactor.io)
- Spring Framework reference, *Web on Reactive Stack* (docs.spring.io)
- Josh Long, *Reactive Spring*
- BlockHound (github.com/reactor/BlockHound)
- JEP 444, *Virtual Threads* (openjdk.org), for its comparison with asynchronous styles
