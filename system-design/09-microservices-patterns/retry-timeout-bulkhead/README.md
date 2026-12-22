# Retry, Timeout and Bulkhead

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Three small patterns that protect a caller from an unreliable dependency:

| Pattern | Question it answers | Protects against |
|---|---|---|
| **Timeout** | How long am I willing to wait? | Hanging calls that hold resources |
| **Retry** | Is it worth trying again? | Brief, transient faults |
| **Bulkhead** | How much of my capacity may this dependency use? | One dependency consuming everything |

```mermaid
flowchart LR
    C["Caller"] --> R["Retry<br/>try again if transient"]
    R --> CB["Circuit breaker<br/>stop if it is really down"]
    CB --> T["Timeout<br/>limit each wait"]
    T --> B["Bulkhead<br/>limit concurrency"]
    B --> D["Dependency"]
```

A **bulkhead** is a watertight wall in a ship: if one compartment floods, the ship stays afloat.

Together with the [circuit breaker](../circuit-breaker-resilience4j) these form the standard resilience toolkit. Add them in this order: **timeouts first** (always), then bulkheads and breakers, and retries last, because retries are the only one that can make an outage *worse*.

## 2. Why It Matters for an Architect

- **Default timeouts are often infinite or very long.** Many production outages are simply threads waiting for an answer that never comes.
- **Retries multiply load exactly when a system is weakest.** A badly designed retry policy turns a small problem into an outage.
- **The settings interact across services.** Timeouts and retries have to be designed for the whole call chain, not one service at a time.
- **Retry safety is an API design question.** Only operations that are idempotent can be repeated safely.

## 3. Scenario: Setting Timeouts

| Timeout | Limits | Typical internal value |
|---|---|---|
| **Connect** | Establishing the TCP connection | 100 ms – 1 s |
| **Read / response** | Waiting for data | A little above p99 or p99.9 |
| **Pool acquisition** | Waiting for a free connection | Short, tens to hundreds of ms |
| **Overall deadline** | The whole operation including retries | From the user's expectation |

A read timeout usually limits the wait for the *next* bytes, not the whole response. A dependency that trickles data can exceed it many times over, which is why an overall deadline is needed.

**How to choose:** if p99 is 180 ms and p99.9 is 400 ms, a 500 ms timeout cuts off fewer than 1 in 1,000 healthy calls. A 200 ms timeout would fail nearly 1 % of healthy calls and add retry load.

### Timeouts must shrink down the chain

```mermaid
sequenceDiagram
    participant U as Client (3 s)
    participant A as Gateway (2.5 s)
    participant B as Orders (1 s)
    participant C as Pricing
    U->>A: request
    A->>B: call
    B->>C: call
    Note over C: slow
    B--xC: gives up at 1 s
    B-->>A: fallback price
    A-->>U: 200, degraded, within 3 s
```

If the inner timeout is *longer* than the outer one, the caller has already left while the inner services keep working on an answer nobody will read. **Deadline propagation** solves this properly: pass the remaining time budget with each call. [gRPC](../../02-networking-and-apis/grpc) has deadlines built in; HTTP needs a header by convention.

> **A timeout does not mean the operation failed.** The payment may have gone through and only the response was lost. Treat the result as *unknown*.

## 4. Scenario: Deciding Whether to Retry

```mermaid
flowchart TB
    F["Call failed"] --> Q1{"Transient?<br/>timeout, reset, 502, 503, 429"}
    Q1 -->|no| S["Do not retry<br/>400, 401, 403, 404, 422"]
    Q1 -->|yes| Q2{"Safe to repeat?<br/>idempotent or has a key"}
    Q2 -->|no| S2["Do not retry<br/>check the status or reconcile"]
    Q2 -->|yes| Q3{"Attempts, time and<br/>retry budget left?"}
    Q3 -->|no| G["Give up: fallback or error"]
    Q3 -->|yes| W["Wait: Retry-After if given,<br/>else backoff + jitter"]
    W --> T["Try again"]
```

| Request | Safe to retry? |
|---|---|
| `GET`, `HEAD` | Yes |
| `PUT`, `DELETE` | Yes, if implemented idempotently |
| `POST` | Only with an [idempotency key](../../07-distributed-systems/idempotency) |
| Connection refused | Yes for any method: the request never arrived |

## 5. Scenario: Backoff and Jitter

Suppose 1,000 clients fail at the same moment.

| Strategy | Waits | Effect |
|---|---|---|
| Immediate | 0, 0, 0 | Hits a struggling service again at once |
| Fixed | 1 s, 1 s, 1 s | All 1,000 return together every second |
| Exponential | 1 s, 2 s, 4 s | Load falls, but still in synchronised waves |
| **Exponential + full jitter** | random in 0–1 s, 0–2 s, 0–4 s | Load spreads out evenly |

```mermaid
flowchart LR
    subgraph NoJitter["Exponential, no jitter"]
        direction LR
        a0["t=0<br/>1,000 calls"] --> a1["t=1 s<br/>1,000 calls"] --> a2["t=3 s<br/>1,000 calls"]
    end
    subgraph Jitter["Exponential, full jitter"]
        direction LR
        b0["t=0<br/>1,000 calls"] --> b1["spread over<br/>0–1 s"] --> b2["spread over the<br/>next 0–2 s"]
    end
```

```
wait = random(0, min(cap, base × 2^retry))      retry = 0, 1, 2, ...
```

Always set a cap, or later waits become absurdly long.

## 6. Scenario: The Retry Storm

Each layer makes up to 3 attempts. The database is overloaded.

```mermaid
flowchart LR
    U["1 user<br/>request"] --> A["Gateway<br/>3 attempts"]
    A -->|"3"| B["Orders<br/>3 attempts"]
    B -->|"9"| C["Pricing<br/>3 attempts"]
    C -->|"27 queries"| D[("Overloaded<br/>database")]
```

3 × 3 × 3 = **27** queries for one user request, sent to a database that is already failing. The extra load prevents recovery even after the original cause has gone. This is a **metastable failure**.

| Defence | How |
|---|---|
| **Retry in one layer** | Normally the one closest to the failure, or the edge; others pass errors through |
| **Retry budget** | Allow retries for at most, say, 10 % of requests. In an outage load rises by 10 %, not 200 % |
| **Circuit breaker** | Stops all attempts once failure is clearly not transient |
| **"Do not retry" signal** | An overloaded service returns an error callers know not to retry |
| **Load shedding** | The dependency rejects early and cheaply |

Remember to count hidden layers: HTTP client libraries, SDKs, the [service mesh](../service-mesh), and users pressing refresh.

## 7. Scenario: Isolating with Bulkheads

```mermaid
flowchart TB
    subgraph Shared["Without bulkheads"]
        T1["200 shared threads"] --> R1["Reviews, slow<br/>takes all 200"]
        T1 -.->|"none left"| P1["Payments"]
    end
    subgraph Isolated["With bulkheads"]
        T2["200 threads"] -->|"max 20"| R2["Reviews, slow<br/>21st call rejected"]
        T2 -->|"max 50"| P2["Payments<br/>unaffected"]
    end
```

| Type | How | Use when |
|---|---|---|
| **Semaphore** | Counts concurrent calls on the caller's thread | Default; works well with virtual threads |
| **Thread pool** | Separate pool and bounded queue | The caller must be able to walk away from a blocked call |
| **Connection pool** | A pool per dependency | Databases and HTTP clients |
| **Deployment** | Separate instances per tenant, tier or workload | Strong isolation is worth the cost |

**Sizing** with Little's Law: 50 calls/s × 0.2 s = 10 concurrent calls on average. Allow for bursts and set the limit at about 20. If a bulkhead of 20 fills up, latency has doubled or traffic has, and rejecting is the right response.

**Virtual threads make bulkheads more important, not less.** A platform thread pool used to cap concurrency by accident. With virtual threads nothing stops 50,000 simultaneous calls to a dependency that can only handle 50. See [Concurrency and Virtual Threads](../../10-java-platform-at-scale/concurrency-and-virtual-threads).

## 8. Scenario: Making the Numbers Add Up

The user-facing budget is **2 s**, and the call is a safe `GET`:

```
attempt 1:  500 ms timeout
wait:       up to 200 ms   (full jitter)
attempt 2:  500 ms timeout
wait:       up to 400 ms
attempt 3:  500 ms timeout
--------------------------------
worst case: 2,100 ms       ✘ over budget
```

Two attempts give a worst case of 500 + 200 + 500 = **1,200 ms** ✔, leaving 800 ms for other work. The second attempt fixes most transient faults; the third rarely justifies its cost on a user-facing path. Background jobs can afford more attempts over a longer time.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Short vs long timeout | Frees resources quickly; cuts off slow successes | Fewer false failures; ties up resources |
| Retry vs fail fast | Hides brief faults; adds load and latency | Predictable; users see more errors |
| Retry in client vs queue | Immediate answer, limited attempts | Survives long outages; result arrives later |
| Semaphore vs thread-pool bulkhead | Cheap; cannot abandon a blocked thread | Can abandon; context switches, lost `ThreadLocal`s |
| Reject vs wait when full | Fast feedback | Absorbs small bursts; queue adds latency |
| Library vs mesh | Knows idempotency and fallbacks | Uniform across languages |

## 10. Anti-patterns

- **No timeout**, or trusting the library default.
- **Retrying everything**, including 400s and non-idempotent writes.
- **Retrying at every layer.**
- **Backoff without jitter.**
- **Inner timeout longer than the outer one.**
- **Holding a database transaction open while retrying a remote call:** it locks rows and connections for the entire wait.
- **Unbounded queue in front of a bulkhead:** it moves the problem into memory and serves requests whose callers have gone.
- **Ignoring `Retry-After`** on 429 and 503 responses.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| HTTP timeouts (Boot 4) | `spring.http.clients.*`, or per group `spring.http.serviceclient.<group>.*` |
| All patterns, with metrics | Resilience4j `@Retry`, `@Bulkhead`, `@TimeLimiter`, `@CircuitBreaker` |
| Built into Spring Framework 7 | `@Retryable`, `@ConcurrencyLimit`, enabled by `@EnableResilientMethods` |
| Database waits | HikariCP `connection-timeout`, JDBC query timeout, `@Transactional(timeout = ...)` |
| Consumer retries | Spring Kafka `DefaultErrorHandler`, `@RetryableTopic`, dead-letter topics |

> **Off-by-one alert.** Resilience4j `max-attempts: 3` means 3 calls in total. Spring Framework 7 `maxRetries = 3` means 1 call plus 3 retries, so 4 in total.

```yaml
spring.http.clients:                 # Spring Boot 4 names
  connect-timeout: 500ms
  read-timeout: 500ms

resilience4j:
  retry:
    instances:
      pricing:
        max-attempts: 2              # includes the first call
        wait-duration: 100ms
        enable-exponential-backoff: true
        exponential-backoff-multiplier: 2
        enable-randomized-wait: true # adds jitter around the wait
        randomized-wait-factor: 0.5
        retry-exceptions:
          - org.springframework.web.client.ResourceAccessException      # I/O error, timeout
          - org.springframework.web.client.HttpServerErrorException     # 5xx
        ignore-exceptions:
          - io.github.resilience4j.circuitbreaker.CallNotPermittedException
  bulkhead:
    instances:
      pricing:
        max-concurrent-calls: 20
        max-wait-duration: 0         # reject immediately when full
```

```java
@Retry(name = "pricing", fallbackMethod = "lastKnownPrice")   // outermost, so it owns the fallback
@CircuitBreaker(name = "pricing")
@Bulkhead(name = "pricing")
public Price priceOf(String sku) {
    return client.price(sku);                                 // GET: safe to repeat
}

Price lastKnownPrice(String sku, Exception e) {
    return cache.lastKnown(sku).orElseThrow(() -> new PriceUnavailableException(sku, e));
}
```

```java
// The same idea with Spring Framework 7 only
@Retryable(maxRetries = 1, delay = 100, jitter = 50, includes = ResourceAccessException.class)
@ConcurrencyLimit(20)      // callers over the limit wait here by default
public Price priceOf(String sku) { return client.price(sku); }
```

`@TimeLimiter` applies to asynchronous return types such as `CompletableFuture`. For blocking calls, use the client's own timeouts.

## 12. Design Checklist

- [ ] Every remote call has connect, read and pool-acquisition timeouts
- [ ] Timeouts come from measured latency and shrink down the chain
- [ ] Worst case (attempts × timeout + waits) fits the caller's budget
- [ ] Only transient errors on idempotent operations are retried
- [ ] Backoff has jitter and a cap; `Retry-After` is respected
- [ ] Exactly one layer retries, including SDKs and the mesh
- [ ] Each important dependency has its own bulkhead
- [ ] A full bulkhead rejects quickly instead of queueing without limit
- [ ] No remote retries inside a database transaction
- [ ] Metrics for timeouts, retries and rejections, tested with injected latency

---

## 13. Interview Questions

1. **How do you choose a timeout?**
   Start from the dependency's latency distribution, slightly above p99 or p99.9, then check that it fits the caller's remaining budget.

2. **When is a retry harmful?**
   When the fault is permanent, the operation is not idempotent, or the dependency is overloaded, because retries add load.

3. **Why add jitter?**
   Clients that failed together would otherwise retry together. Randomness spreads them out.

4. **What is retry amplification, and how do you prevent it?**
   Attempts multiply across layers: three layers of three give 27. Retry in one layer, use a retry budget and add circuit breakers.

5. **A payment call timed out. What do you do?**
   The result is unknown. Retry with the same idempotency key, or query the payment's status. Never send a fresh charge blindly.

6. **Bulkhead vs rate limiter?**
   A bulkhead limits *concurrent* calls. A [rate limiter](../rate-limiting) limits calls *per unit of time*.

7. **Bulkhead vs circuit breaker?**
   A bulkhead limits damage at all times, even before a failure is detected. A breaker reacts to observed failures and stops the calls.

8. **Do virtual threads remove the need for bulkheads?**
   No. They make waiting cheap for the caller, but the dependency, its connections and memory are still limited.

---

## 14. References

- Michael Nygard, *Release It!* (2nd ed., 2018)
- Marc Brooker, *Exponential Backoff and Jitter* (AWS Architecture Blog, 2015)
- Marc Brooker, *Timeouts, retries, and backoff with jitter* (Amazon Builders' Library)
- Google, *Site Reliability Engineering*, chapters 21 and 22 on overload and cascading failures
- Nathan Bronson et al., *Metastable Failures in Distributed Systems* (HotOS 2021)
- Resilience4j documentation (resilience4j.readme.io)
- Spring Framework reference, *Resilience Features* (docs.spring.io)
