# Level 8 – Virtual Threads, Scoped Values and Structured Concurrency

Topics 83–94. Goal: use Project Loom correctly: where it changes architecture, where it doesn't, and what still limits capacity.

---

## 83. The virtual-thread model

A **virtual thread** (final in JDK 21, JEP 444) is a `java.lang.Thread` implemented by the JVM, not the OS. The JVM schedules many virtual threads onto a small `ForkJoinPool` of **carrier** platform threads (default: one per core).

```
virtual threads:   v1  v2  v3  v4  v5 ... v100000   (heap objects; stack frames stored as chunks on the heap)
                    │ mount / unmount
carriers:         [c1] [c2] [c3] [c4]               (platform threads, ~#cores)
```

When a virtual thread performs a blocking operation (socket read, `sleep`, `BlockingQueue.take`, `ReentrantLock.lock`, `Future.get`...), the JDK **unmounts** it: its stack is saved to the heap and the carrier picks up another virtual thread. When the I/O is ready, it is re-mounted, possibly on another carrier. Blocking becomes cheap, so the simple thread-per-request style scales to hundreds of thousands of concurrent requests.

---

## 84. Creating virtual threads

```java
Thread.startVirtualThread(task);
Thread vt = Thread.ofVirtual().name("order-", 0).start(task);
ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    Future<Integer> f = executor.submit(() -> stockFor(sku));
}   // close() waits for all tasks
```

Properties: always daemon, priority fixed at NORMAL, no thread groups, `isVirtual()` is true. They support `ThreadLocal`, interruption, `synchronized` and all j.u.c APIs. Lab 08 starts 100,000 of them in a unit test in well under a second.

Scheduler tuning (rarely needed): `-Djdk.virtualThreadScheduler.parallelism=N`, `-Djdk.virtualThreadScheduler.maxPoolSize=M`.

---

## 85. When virtual threads help, and when they don't

**They help** when you have many concurrent tasks that spend most of their time **waiting**: HTTP handlers calling databases and services, fan-out to many endpoints, message consumers doing I/O. Throughput rises because concurrency is no longer capped by platform-thread count.

**They don't help**:
- **CPU-bound** work: still limited by cores. A virtual thread is not faster than a platform thread; use a bounded pool or Fork/Join.
- **Latency of a single request**: it doesn't get faster; the server gets more of them through.
- When the bottleneck is **downstream** (a DB with 20 connections): see topic 94.

They change the **scaling** model, not the **speed** of code.

---

## 86. Pinning

A virtual thread is **pinned** when it can't unmount while blocking, so it holds its carrier for the duration. With enough pinned threads, all carriers are stuck and every other virtual thread starves.

| JDK | Pins the carrier |
|---|---|
| 21–23 | blocking inside a **`synchronized`** block/method, or in `Object.wait()`; blocking in native code / foreign functions |
| **24+** (JEP 491) | `synchronized` and `Object.wait()` **no longer pin**. Still pinned: native methods and foreign (FFM) calls that block, and a few class-loading/initialization paths |

Diagnosing on the JDK you actually run:
- JFR event **`jdk.VirtualThreadPinned`** (enabled by default, threshold 20 ms) records where pinning happened, with a stack trace. Check it in load tests.
- `-Djdk.tracePinnedThreads` existed in JDK 21–23 and was **removed in JDK 24**.
- On JDK 21–23, replace `synchronized` around blocking I/O with `ReentrantLock` in hot paths (many drivers, e.g. recent JDBC drivers, already did). On 24+, that migration is no longer needed for pinning.

---

## 87. Don't pool virtual threads; limit the resource instead

Pooling exists to amortize expensive thread creation. Virtual threads are cheap, so **one per task**, created and discarded. A "pool of 100 virtual threads" is a semaphore with extra steps.

If something must be limited (a rate-limited API, a DB pool), limit **that**, with a `Semaphore` or bulkhead around the call (Lab 08 `VirtualThreadFanOut`: 10,000 tasks, never more than 10 concurrent DB calls).

**Pitfalls.**
- `Executors.newFixedThreadPool(200, virtualThreadFactory)` still caps concurrency at 200, so you've gained little.
- Code that relied on a small pool *as* a rate limiter loses that limit when you switch to virtual threads. Find those implicit limits before migrating.

---

## 88. ThreadLocal with virtual threads

`ThreadLocal` works, but:
- With one thread per task, a thread-local **cache** (e.g. a per-thread `SimpleDateFormat`, buffers) is created per task and never reused, wasting memory at a million threads. Use immutable/thread-safe objects (`DateTimeFormatter`) or a real object pool.
- Context thread-locals (MDC, security) are fine, though `ScopedValue` is cleaner.
- `InheritableThreadLocal` copies values to every child thread: costly with large fan-out.
- `jdk.internal`-style tuning flags for disabling thread-locals on virtual threads are not public API; don't rely on them.

---

## 89. Scoped values (final in JDK 25)

`ScopedValue<T>` (JEP 506, final in JDK 25) is an immutable, scope-bound replacement for using `ThreadLocal` as an implicit parameter (Lab 08 `RequestContext`).

```java
static final ScopedValue<User> CURRENT_USER = ScopedValue.newInstance();

ScopedValue.where(CURRENT_USER, user).run(() -> handle(request));   // bound only inside run()

// deep in the call stack
User u = CURRENT_USER.get();           // NoSuchElementException if unbound
User u2 = CURRENT_USER.orElse(ANONYMOUS);
```

| | `ThreadLocal` | `ScopedValue` |
|---|---|---|
| Mutability | `set()` anywhere | immutable; rebind in a nested scope only |
| Lifetime | until `remove()` (leaks in pools) | ends with the scope, guaranteed |
| Inheritance | copied (`InheritableThreadLocal`) | shared, zero-copy, with `StructuredTaskScope` forks |
| Cost | map lookup per thread | optimized for frequent reads |

Use for: request/tenant/user context, transaction-like context in frameworks, anything you'd have passed through 10 layers of method parameters.

---

## 90. Structured concurrency (preview)

**Idea:** if a task splits into concurrent subtasks, they should all finish (or be cancelled) before the task's block ends, just as a method call returns before its caller continues. No orphan threads, errors propagate to the parent, cancellation flows down, and thread dumps show the parent/child tree.

Status: preview in JDK 21–26; redesigned in JDK 25 (JEP 505, `StructuredTaskScope.open`), with further changes in JDK 26 (JEP 525). Preview APIs need `--enable-preview` and the **exact** JDK release; expect changes. Lab 10 targets JDK 26.

```java
// All must succeed (the default joiner): first failure cancels the rest, join() throws
try (var scope = StructuredTaskScope.open()) {
    Subtask<User> user = scope.fork(() -> findUser(id));
    Subtask<List<Order>> orders = scope.fork(() -> findOrders(id));
    scope.join();                                         // throws FailedException
    return new Dashboard(user.get(), orders.get());
}   // close(): every fork is guaranteed done

// First success wins (hedging), whole scope has a deadline
try (var scope = StructuredTaskScope.open(Joiner.<String>anySuccessfulOrThrow(),
                                          cfg -> cfg.withTimeout(Duration.ofSeconds(1)))) {
    replicas.forEach(r -> scope.fork(() -> query(r)));
    return scope.join();                                  // the winner; losers are interrupted
}
```

Joiners decide the policy (JDK 26 names): `awaitAll()`, `awaitAllSuccessfulOrThrow()`, `allSuccessfulOrThrow()` (returns the results as a `List`), `anySuccessfulOrThrow()` (JDK 25 called it `anySuccessfulResultOrThrow`), `allUntil(predicate)`, or your own `Joiner`. Lab 10 checks that a failing subtask causes its sibling to be interrupted before `join()` returns, and that the deadline cancels everything.

**Compared with `CompletableFuture`:** structured concurrency cancels by interrupting real threads, keeps the lifetime bounded by a block, and reads as sequential code. CF is unstructured: futures outlive the method that created them unless you manage them.

---

## 91. Virtual threads in Spring Boot

- Spring Boot 3.2+: `spring.threads.virtual.enabled=true` runs Tomcat/Jetty request handling, `@Async`, `@Scheduled`, Kafka/RabbitMQ listeners and the `applicationTaskExecutor` on virtual threads.
- The **HikariCP pool size** is now the real concurrency limit for DB work. Requests wait for a connection (`connectionTimeout`, default 30 s) instead of for a thread. Set that timeout low and monitor `hikaricp.connections.pending`.
- `@Transactional`, Spring Security and MDC still work because the request stays on one (virtual) thread.
- Check pinning with JFR under load if you're on JDK 21–23.

---

## 92. Migrating to virtual threads: a checklist

1. JDK 21+, ideally **24+** (no `synchronized` pinning).
2. Find implicit limits: pools sized to protect a dependency → replace with explicit semaphores/bulkheads.
3. Size connection pools and rate limits deliberately; set acquisition timeouts.
4. Remove thread-local caches of expensive objects.
5. Keep CPU-heavy work on a bounded platform pool.
6. Load-test with JFR on: `jdk.VirtualThreadPinned`, `jdk.VirtualThreadSubmitFailed`, carrier utilization, GC (stacks now live on the heap).
7. Update dashboards: "active threads" no longer measures load. Watch in-flight requests, pool wait time and queue depth.

---

## 93. Concurrency features by JDK version

| JDK | Feature |
|---|---|
| 5 | `java.util.concurrent` (JSR-166): executors, locks, atomics, concurrent collections; new JMM (JSR-133) |
| 7 | Fork/Join, `Phaser`, `TransferQueue`, `ThreadLocalRandom` |
| 8 | `CompletableFuture`, `StampedLock`, `LongAdder`, CHM rewrite, parallel streams |
| 9 | `VarHandle`, `Flow`, `orTimeout`/`completeOnTimeout`, `Thread.onSpinWait` |
| 15 | biased locking disabled (JEP 374) |
| 19 | `ExecutorService.close()`, `Future.state()/resultNow()` |
| **21** | **virtual threads** (JEP 444), `Thread.Builder`; structured concurrency & scoped values in preview |
| 23 | new lightweight locking becomes default |
| **24** | **`synchronized` no longer pins virtual threads** (JEP 491); `Gatherers.mapConcurrent` (JEP 485) |
| **25 (LTS)** | **scoped values final** (JEP 506); structured concurrency 5th preview with `open()` API (JEP 505) |
| 26 | structured concurrency 6th preview (JEP 525) |

---

## 94. Concurrency is not capacity

The most important architecture point of this level. Count, for each request path:

- **Active work**: tasks currently running.
- **Waiting work**: tasks queued anywhere (executor queues, semaphore waiters, connection-pool waiters, OS socket backlog).
- **Scarce dependencies**: DB connections, downstream rate limits, CPU cores, memory per in-flight request.

Virtual threads raise the limit on *active waiting tasks* to "practically unlimited". The scarce dependencies don't change. A service that accepted 200 concurrent requests and now accepts 20,000 will push 100× more load onto its database, or queue 19,800 requests inside HikariCP with 30-second timeouts.

So every architecture with high concurrency needs **explicit admission control**: bounded queues, semaphores with `tryAcquire` timeouts, rate limiters, load shedding (topic 110), and timeouts on every wait.
