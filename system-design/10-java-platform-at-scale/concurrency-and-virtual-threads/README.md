# Concurrency and Virtual Threads

> Status: DONE. Notes only. Runnable virtual-thread code lives in [Module 01](#10-java--spring-toolkit).

## 1. Concept

| | **Platform thread** | **Virtual thread** |
|---|---|---|
| Backed by | One operating-system thread | The JVM; borrows a *carrier* thread to run |
| Cost | A reserved stack, often 1 MB of address space | A small, growing stack on the heap |
| Realistic count | Thousands | Hundreds of thousands |
| While blocked on I/O | Holds the OS thread | Releases the carrier |
| Pooling | Yes | **Never**: create one per task |
| Best for | CPU-bound work | Work that mostly waits |

```mermaid
flowchart TB
    subgraph VT["Many virtual threads"]
        V1["request 1<br/>running"]
        V2["request 2<br/>waiting for DB"]
        V3["request 3<br/>waiting for HTTP"]
        V4["request 4<br/>running"]
    end
    subgraph CT["Few carrier threads, about one per core"]
        C1["carrier 1"]
        C2["carrier 2"]
    end
    V1 -->|mounted| C1
    V4 -->|mounted| C2
    V2 -.->|"unmounted, stack kept on heap"| HEAP[("Heap")]
    V3 -.-> HEAP
    C1 --> CPU["CPU cores"]
    C2 --> CPU
```

Virtual threads give **scale, not speed**. One request does not get faster. The server can simply have many more requests *waiting* at once.

## 2. Why It Matters for an Architect

- **Simple blocking code scales again.** For many I/O-bound services this removes the main reason to adopt a reactive stack.
- **Bottlenecks move.** The Tomcat pool used to cap concurrency by accident. Without it, the next limit is your database or a partner's API.
- **It is a platform decision.** The JDK version matters: JDK 21 has a serious pinning problem that JDK 24 fixed.
- **Concurrency bugs are design bugs.** Races come from shared mutable state, and no thread type repairs that.

## 3. Scenario: 200 Threads, 10 % CPU

A service calls a partner that takes 1 s. Tomcat has its default 200 threads.

```
Little's Law:   throughput = concurrency / latency
200 threads:    200 / 1 s  = 200 requests/s, however idle the CPU is
2,000 req/s needs 2,000 requests in flight
```

```mermaid
sequenceDiagram
    participant R as Request
    participant V as Virtual thread
    participant C as Carrier
    participant D as Partner API
    R->>V: start one thread for this request
    V->>C: mount, run code
    V->>D: blocking call
    V-->>C: unmount
    Note over C: runs other requests meanwhile
    D-->>V: response after 1 s
    V->>C: mount again, maybe on another carrier
    V-->>R: response
```

Virtual threads raise the 200 limit without new code. **First ask whether the partner accepts 2,000 concurrent calls.**

> **Code:** `concurrencyNeeded` and `maxThroughput` in [`QueueingMath`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/queueing/QueueingMath.java) do this arithmetic.

## 4. Scenario: Pinning, or Why the JDK Version Matters

A virtual thread is **pinned** when it cannot leave its carrier while blocked. On JDK 21 this happens when it blocks inside `synchronized`. Enough pinned threads use up all carriers, and the whole service stalls.

2,000 tasks, each sleeping 50 ms, on 8 carriers:

| Executor | JDK 21 | JDK 25 |
|---|---|---|
| Platform pool of 200 | 744 ms | 630 ms |
| Virtual threads | 183 ms | 181 ms |
| Virtual threads, sleeping inside `synchronized` | **15,514 ms** | 76 ms |

Each task locked its *own* object, so there was no contention: the JDK 21 result is pure pinning (2,000 × 50 ms ÷ 8 carriers = 12.5 s at best). The differences between the small numbers are start-up noise. The carrier count was fixed at 8 for this test.

| Your JDK | Do this |
|---|---|
| 21 to 23 | Find pinning with JFR (`jdk.VirtualThreadPinned`). Update drivers and libraries. Replace `synchronized` around I/O with `ReentrantLock` |
| 24 and later | `synchronized` no longer pins. Native calls and a few JVM-internal cases still do |

## 5. Scenario: The Limit You Did Not Know You Had

A team enables virtual threads. Load tests look great. In production 5,000 requests arrive together:

```mermaid
flowchart LR
    subgraph Before["Before: hidden limit"]
        A1["5,000 requests"] --> A2["200 Tomcat threads<br/>others queue here"] --> A3["Pool of 20<br/>max 180 waiting"] --> A4[("Database")]
    end
    subgraph After["After: limit removed"]
        B1["5,000 requests"] --> B2["5,000 virtual threads"] --> B3["Pool of 20<br/>4,980 waiting"] --> B4[("Database")]
        B3 -.->|"connection timeout"| B5["Mass failures"]
    end
```

The database is still safe because its connection pool has a limit. An HTTP dependency often has none. **Replace the accidental limit with a deliberate one**, per dependency:

```java
/** Caps concurrent calls to one dependency and rejects quickly instead of queueing without limit. */
public final class Bulkhead {
    private final Semaphore permits;
    private final Duration maxWait;

    public Bulkhead(int maxConcurrent, Duration maxWait) {
        this.permits = new Semaphore(maxConcurrent);
        this.maxWait = maxWait;
    }

    public <T> T call(Callable<T> task) throws Exception {
        if (!permits.tryAcquire(maxWait.toMillis(), TimeUnit.MILLISECONDS)) {
            throw new RejectedExecutionException("bulkhead full");   // map to 503
        }
        try {
            return task.call();
        } finally {
            permits.release();
        }
    }
}
```

Do **not** limit concurrency by pooling virtual threads. A semaphore says what you mean, and each dependency gets its own number.

> **Code:** [`PoolExhaustion`](../../05-databases/jpa-hibernate-performance/src/main/java/com/sysdesign/jpa/PoolExhaustion.java) shows what the caller after the last free connection experiences, and sizes a pool with Little's Law.

## 6. Scenario: One Page, Three Calls

Loading a page needs product, price and reviews. In sequence the latencies add up; in parallel you wait for the slowest.

```mermaid
flowchart TB
    P["load page"] --> S{{"scope"}}
    S --> A["product 100 ms"]
    S --> B["price 150 ms"]
    A --> J["join: all succeeded?"]
    B --> J
    J -->|yes| OK["page after about 150 ms"]
    J -->|"one failed or timeout"| X["cancel the others,<br/>throw"]
```

**Structured concurrency** ties subtasks to the block that started them: none can outlive it, and one failure cancels the rest. It is still a **preview API** in JDK 25 and 26 (`--enable-preview`) and its shape has changed between releases, so keep it out of shared libraries for now.

```java
// JDK 25 and 26, preview
static Page load(String id) throws InterruptedException {
    try (var scope = StructuredTaskScope.open(
            Joiner.<String>awaitAllSuccessfulOrThrow(),
            cf -> cf.withTimeout(Duration.ofMillis(500)))) {
        Subtask<String> product = scope.fork(() -> productClient.fetch(id));
        Subtask<String> price = scope.fork(() -> priceClient.fetch(id));
        scope.join();                                     // throws if one failed or time ran out
        return new Page(product.get(), price.get());
    }
}
```

Without preview features, use `CompletableFuture` on a virtual-thread executor. Cancellation is then your job.

> **Code:** [`FanOutClient`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/fanout/FanOutClient.java) has `sequential`, `parallel` and `hedged` versions. [`GracefulDegradation`](../../01-fundamentals/availability-and-reliability/src/main/java/com/sysdesign/availability/degradation/GracefulDegradation.java) adds a timeout and a fallback.

## 7. Scenario: Shared State

```java
// Broken: two threads can both see null, and both create an account
if (accounts.get(id) == null) accounts.put(id, new Account(id));

// Correct: one atomic operation
accounts.computeIfAbsent(id, Account::new);
```

Prefer the first option in this list that works:

1. **Do not share.** Keep state in the request or the database.
2. **Share immutable data**, such as records.
3. **Use concurrent classes**: `ConcurrentHashMap`, `LongAdder` for busy counters, `AtomicReference`.
4. **Lock**, for a short time, never around a remote call.

A lock works inside **one JVM only**. With several instances, use a database constraint, optimistic locking or a [distributed lock](../../07-distributed-systems/distributed-locks).

> **Code:** [`VersionedRepository`](../../01-fundamentals/consistency-models/src/main/java/com/sysdesign/consistency/optimistic/VersionedRepository.java) implements optimistic locking.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Virtual vs platform threads | Huge I/O concurrency; needs explicit limits | Natural cap; wasteful while waiting |
| Virtual threads vs reactive | Readable, easy to debug; no built-in backpressure | Backpressure and streaming; harder code |
| Reject vs queue when full | Quick feedback | Absorbs bursts; adds latency and memory |
| `synchronized` vs `ReentrantLock` | Simple; pins on JDK 21 to 23 | `tryLock` with timeout; must unlock in `finally` |
| `ThreadLocal` vs `ScopedValue` | Supported everywhere; mutable, easy to leak | Immutable and bounded; final since JDK 25 |

## 9. Anti-patterns

- **Pooling virtual threads.**
- **Running CPU-heavy work on virtual threads.** There are still only as many cores. Long computations hold carriers and starve other requests.
- **Unbounded queues.** `Executors.newFixedThreadPool` has one: overload turns into memory growth and requests nobody waits for.
- **Caching expensive objects in a `ThreadLocal`.** With a thread per task, every request creates its own copy.
- **Using the common pool for blocking calls**: `CompletableFuture.supplyAsync(task)` without an executor, or blocking in `parallelStream()`.
- **Swallowing `InterruptedException`.** It breaks cancellation and shutdown. Rethrow it or restore the flag.
- **Raising the connection pool to match the thread count.** It moves the queue into the database.

## 10. Java / Spring Toolkit

```yaml
spring:
  threads.virtual.enabled: true        # default is false; needs Java 21+
  datasource.hikari:
    maximum-pool-size: 20              # now one of your real concurrency limits
    connection-timeout: 1000           # ms: fail fast instead of piling up
```

With this setting Boot runs Tomcat request handling, `@Async` and scheduled tasks on virtual threads. `server.tomcat.threads.max` then no longer caps requests, and `server.tomcat.max-connections` (8192) remains.

```java
@Configuration
@EnableResilientMethods                              // Spring Framework 7
class ResilienceConfig {}

@Service
class PartnerClient {
    @ConcurrencyLimit(20)                            // callers over the limit wait by default
    public Quote quote(String sku) { return http.quote(sku); }
}
```

| Need | Tool |
|---|---|
| Thread per task | `Executors.newVirtualThreadPerTaskExecutor()` |
| CPU-bound pool | `ThreadPoolExecutor` with a bounded queue and a rejection policy |
| Limit a dependency | `Semaphore`, `@ConcurrencyLimit`, Resilience4j `Bulkhead` |
| See pinning | JFR: `jfr view pinned-threads app.jfr` |
| Dump including virtual threads | `jcmd <pid> Thread.dump_to_file -format=json threads.json` (`jstack` leaves them out) |

> **Code:** [`LoadLevelingQueue`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/async/LoadLevelingQueue.java) is a bounded queue that rejects when full. [`ReverseProxy`](../../03-load-balancing-and-proxies/reverse-proxy/src/main/java/com/sysdesign/proxy/ReverseProxy.java) and [`TcpLoadBalancer`](../../03-load-balancing-and-proxies/load-balancers/src/main/java/com/sysdesign/lb/l4/TcpLoadBalancer.java) are blocking servers on virtual threads.

## 11. Design Checklist

- [ ] Workload is classified: I/O-bound or CPU-bound
- [ ] JDK is 24 or later, or pinning has been checked with JFR
- [ ] Every dependency has an explicit concurrency limit and a timeout
- [ ] Every queue is bounded, with a decision for when it is full
- [ ] Connection pools are sized from Little's Law and the database's total limit
- [ ] CPU-heavy work has its own bounded pool
- [ ] No in-memory lock is expected to work across instances
- [ ] `ThreadLocal` use in code and libraries is reviewed
- [ ] Interruption is respected, so shutdown works
- [ ] Load tests include a *slow* dependency, not only a fast one

---

## 12. Interview Questions

1. **What do virtual threads improve?**
   Throughput of I/O-bound work, by making waiting cheap. They do not reduce the latency of a single request or speed up computation.

2. **What is pinning?**
   A blocked virtual thread that cannot release its carrier. On JDK 21 to 23 `synchronized` causes it; from JDK 24 mainly native calls do.

3. **Why not pool virtual threads?**
   Pools exist to reuse expensive things. Virtual threads are cheap, so limit the scarce resource with a semaphore instead.

4. **What can go wrong when you switch them on?**
   The thread pool's hidden limit disappears. Connection pools and downstream services take the full load.

5. **How do you size a thread pool?**
   CPU-bound: about the number of cores. I/O-bound: throughput × latency, plus headroom, capped by what the dependency can take.

6. **Why is an unbounded queue dangerous?**
   Overload is hidden until memory runs out, and by then the queued requests have already timed out at the client.

7. **`synchronized` protects the balance, but two pods still overdraw it. Why?**
   The lock exists in one JVM. Use a conditional update, optimistic locking or a constraint in the database.

8. **What does structured concurrency add to `CompletableFuture`?**
   A clear lifetime: subtasks cannot leak, failure cancels siblings, and a thread dump shows the parent-child relation.

---

## 13. References

- Brian Goetz et al., *Java Concurrency in Practice* (2006)
- JEP 444 (Virtual Threads), JEP 491 (Synchronize Virtual Threads without Pinning), JEP 505 and 525 (Structured Concurrency), JEP 506 (Scoped Values) (openjdk.org)
- Oracle, *Java Core Libraries: Virtual Threads* (docs.oracle.com)
- Spring Boot reference, *Task Execution and Scheduling* (docs.spring.io)
- HikariCP wiki, *About Pool Sizing* (github.com/brettwooldridge/HikariCP)
