# Java Concurrency for Java Solution Architects — Documentation

A complete Java concurrency track, from threads and the memory model to virtual threads, structured concurrency and system-level concurrency architecture.
Target version: **JDK 25 LTS** (notes for 21 and 24 where behaviour differs; structured concurrency shown on JDK 26 preview). Hands-on coding labs are in a separate folder: [`../labs/`](../labs/README.md).

## How each topic is written

Every topic follows the same shape where it applies:

- **Concept**: what it is and how it works.
- **Example**: Java you can run (most examples are taken from, or tested in, the labs).
- **Architect's view**: trade-offs, when to use it, how it affects system design.
- **Pitfalls**: what breaks in production.

## Levels

| Level | File | Topics |
|-------|------|--------|
| 1 – Foundations | [01-foundations.md](01-foundations.md) | 1–10 |
| 2 – The Java Memory Model | [02-java-memory-model.md](02-java-memory-model.md) | 11–20 |
| 3 – Locks and synchronization | [03-locks-and-synchronization.md](03-locks-and-synchronization.md) | 21–32 |
| 4 – Atomics and non-blocking algorithms | [04-atomics-and-nonblocking.md](04-atomics-and-nonblocking.md) | 33–40 |
| 5 – Synchronizers and concurrent collections | [05-synchronizers-and-concurrent-collections.md](05-synchronizers-and-concurrent-collections.md) | 41–55 |
| 6 – Executors, thread pools, Fork/Join | [06-executors-and-thread-pools.md](06-executors-and-thread-pools.md) | 56–70 |
| 7 – CompletableFuture and async | [07-completablefuture-and-async.md](07-completablefuture-and-async.md) | 71–82 |
| 8 – Virtual threads, scoped values, structured concurrency | [08-virtual-threads-and-structured-concurrency.md](08-virtual-threads-and-structured-concurrency.md) | 83–94 |
| 9 – Testing, debugging, performance | [09-testing-debugging-performance.md](09-testing-debugging-performance.md) | 95–106 |
| 10 – Concurrency architecture | [10-architecture-patterns.md](10-architecture-patterns.md) | 107–120 |

## Topic index

**1 Foundations:** 1 concurrency vs parallelism, Amdahl, Little · 2 processes, platform vs virtual threads · 3 creating threads, `Thread.Builder` · 4 thread states · 5 join/sleep/yield · 6 interruption · 7 daemon, priorities, names · 8 uncaught exception handlers · 9 `ThreadLocal` · 10 race conditions, thread safety

**2 JMM:** 11 why a memory model · 12 happens-before · 13 `volatile` · 14 `synchronized` and memory · 15 `final` and immutability · 16 safe publication · 17 double-checked locking, holder idiom · 18 `VarHandle` access modes, fences · 19 false sharing, `@Contended` · 20 data races, tearing

**3 Locks:** 21 monitors, reentrancy · 22 `wait`/`notify` · 23 `ReentrantLock` · 24 `Condition` · 25 `ReadWriteLock` · 26 `StampedLock` · 27 deadlock · 28 livelock, starvation · 29 reducing contention · 30 HotSpot lock implementation · 31 `LockSupport`, AQS · 32 choosing a mechanism

**4 Atomics:** 33 CAS · 34 atomic classes · 35 `LongAdder` · 36 ABA · 37 field updaters, VarHandle CAS · 38 lock-free structures · 39 progress guarantees · 40 spin-waiting

**5 Synchronizers & collections:** 41 `CountDownLatch` · 42 `CyclicBarrier` · 43 `Phaser` · 44 `Semaphore` · 45 `Exchanger` · 46 synchronized wrappers · 47 `ConcurrentHashMap` · 48 copy-on-write lists · 49 `BlockingQueue` family · 50 `ConcurrentLinkedQueue` · 51 skip lists · 52 producer–consumer · 53 immutable collections · 54 iteration semantics · 55 choosing a collection

**6 Executors:** 56 executor hierarchy · 57 `Future` · 58 `ThreadPoolExecutor` anatomy · 59 rejection, back-pressure · 60 `Executors` hazards · 61 pool sizing · 62 shutdown, `close()` · 63 `invokeAll`/`invokeAny`, completion service · 64 scheduled executors · 65 Fork/Join, work stealing · 66 parallel streams, common pool, `Gatherers.mapConcurrent` · 67 `ManagedBlocker` · 68 execute vs submit exceptions · 69 pool monitoring · 70 bulkheads

**7 Async:** 71 `CompletableFuture` basics · 72 compose/combine · 73 which thread runs a stage · 74 exception handling · 75 timeouts · 76 fan-out/fan-in · 77 cancellation · 78 async patterns · 79 `Flow` / reactive streams · 80 CF vs reactive vs virtual threads · 81 context propagation · 82 anti-patterns

**8 Loom:** 83 virtual-thread model · 84 creating virtual threads · 85 when they help · 86 pinning (JDK 21 vs 24+) · 87 don't pool them · 88 `ThreadLocal` with virtual threads · 89 scoped values · 90 structured concurrency · 91 Spring Boot · 92 migration checklist · 93 features by JDK version · 94 concurrency ≠ capacity

**9 Testing & performance:** 95 why bugs are hard · 96 deterministic tests · 97 jcstress · 98 JMH · 99 thread dumps · 100 JFR · 101 deadlock detection · 102 static analysis · 103 contention · 104 pool starvation, thread leaks · 105 observability · 106 Amdahl, USL, Little

**10 Architecture:** 107 decision framework · 108 immutability, actors · 109 single writer, Disruptor · 110 back-pressure, load shedding · 111 timeouts, retries, circuit breakers · 112 idempotency · 113 distributed locks, fencing · 114 cache stampedes, single flight · 115 rate limiting · 116 transactions and threads · 117 Spring `@Async`/`@Scheduled` · 118 graceful shutdown · 119 anti-pattern catalogue · 120 review checklist + interview questions

## Suggested path

- **Senior developer refresh:** Levels 1–3, 5–7, then Lab 01–07.
- **Architect track:** Levels 6, 8, 10 first (capacity, lifetime, cross-instance coordination), then Level 9 for diagnosing production issues, Labs 06–10.
