# Level 10 – Concurrency Architecture for Solution Architects

Topics 107–120. Goal: turn the mechanisms of Levels 1–9 into system-level decisions: what to share, where to queue, how to limit, how to coordinate across instances, and how to review a design.

---

## 107. A decision framework

Ask, in this order:

1. **Can I avoid sharing?** Partition by key, confine state to one thread or actor, pass messages. No sharing = no locks.
2. **Can I avoid mutation?** Immutable values, copy-on-write snapshots, event sourcing.
3. **Is the coordination inside one JVM or across instances?** JVM tools (locks, atomics) are useless across instances (topic 113).
4. **Is the work I/O-bound or CPU-bound?** I/O → virtual threads or async with bounded concurrency; CPU → bounded platform pool / Fork/Join sized to cores.
5. **What are the scarce resources and their limits?** DB connections, downstream quotas, memory. Put an explicit limit and a timeout in front of each.
6. **What happens on overload?** Queue (bounded, with a max wait), reject (fast 429/503), degrade (fallbacks), or shed (drop low-priority work).
7. **What is the lifetime of every task?** Who owns it, who sees its failure, who waits for it, who cancels it when the request ends or the service shuts down.

---

## 108. Immutability, message passing and actors

- **Immutable domain objects** (records, value objects) can be shared freely across threads and caches.
- **Message passing**: threads (or virtual threads) own state privately and communicate through queues. The `BlockingQueue` producer–consumer (Lab 05) is the simplest form.
- **Actor model** (Akka/Pekko, Orleans-style virtual actors): each actor processes one message at a time from its mailbox, so its state needs no locks; concurrency comes from many actors. Natural for per-entity workflows (one actor per order, per device).

Trade-off: no locks and clear ownership, but you take on asynchronous messaging (ordering, mailbox growth, back-pressure, request/reply).

---

## 109. Single-writer principle and the Disruptor

If only one thread ever writes a piece of state, writes need no locks and no CAS, and the cache line it lives on never bounces between cores. Readers only need visibility (`volatile`/release-acquire).

- **Sharding by key**: route all events for `accountId` to worker `hash(accountId) % N`. Each worker is the single writer for its accounts; ordering per account is preserved for free. Kafka partitions apply the same idea across machines.
- **LMAX Disruptor**: a pre-allocated ring buffer with sequence counters, mechanical-sympathy padding against false sharing, and a single writer per sequence. Millions of events per second with microsecond latency; used in trading systems and inside Log4j2's async loggers.

---

## 110. Back-pressure, admission control and load shedding

Unbounded acceptance is the root of most overload outages. Every layer needs an explicit limit:

| Layer | Limit |
|---|---|
| Ingress (gateway / LB) | rate limits per client, max connections |
| Server | max concurrent requests (Tomcat `maxThreads` + `acceptCount`, or a semaphore filter with virtual threads) |
| Executors | bounded queues + rejection policy |
| Dependencies | per-dependency semaphores/bulkheads + timeouts |
| Streams | demand-based back-pressure (Reactive Streams, Kafka consumer `max.poll.records`) |

Strategies when full: **reject early** (cheap, keeps latency good for admitted requests), **adaptive concurrency limits** (Netflix `concurrency-limits`: adjust the limit from observed latency, TCP-Vegas style), **priority shedding** (drop analytics before checkout), **deadline propagation** (don't start work whose caller has already given up).

---

## 111. Timeouts, retries and circuit breakers under concurrency

- **Timeouts everywhere**, and *budgeted*: if the request has 1 s, the three downstream calls can't each have 1 s. Propagate the remaining deadline.
- **Retries multiply load**: 3 layers × 3 retries = 27 calls per user request during an outage. Retry at one layer only, with exponential back-off **and jitter**, and only idempotent operations. Use a retry budget (e.g. retries ≤ 10% of calls).
- **Circuit breakers** stop calling a failing dependency so threads and permits aren't burned waiting on it, and give it room to recover.
- **Bulkheads** (topic 70) limit the blast radius.
- Order of decorators (Resilience4j): `Retry(CircuitBreaker(RateLimiter(TimeLimiter(Bulkhead(call)))))`. The exact order matters and should be a deliberate choice.

---

## 112. Idempotency and at-least-once processing

Concurrency plus retries means **duplicates will happen**: a client retries after a timeout though the first call succeeded; a consumer crashes after processing but before committing the offset.

- Give commands an **idempotency key**; store processed keys with the result in the same transaction as the effect (`INSERT ... ON CONFLICT DO NOTHING` / unique constraint).
- Make handlers **idempotent by design**: `SET status = 'PAID'` instead of `balance = balance - x` without a guard.
- **Transactional outbox**: write the event to an outbox table in the same DB transaction as the state change; a relay publishes it. No lost events, possible duplicates → idempotent consumers.

---

## 113. Distributed concurrency: JVM locks don't cross instances

`synchronized` and `ReentrantLock` protect one JVM. Five replicas of a service mean five independent locks. For cross-instance coordination:

| Need | Tool |
|---|---|
| Prevent lost updates on a row | **optimistic locking** (version column, JPA `@Version`) → retry on conflict |
| Serialize work on a row while you hold it | **pessimistic locking** `SELECT ... FOR UPDATE` (short transactions only); `SKIP LOCKED` for work queues |
| Only one instance runs a job | DB-based lease (ShedLock), leader election (Kubernetes Lease, ZooKeeper, etcd) |
| Uniqueness | unique constraints, not "check then insert" |
| Distributed mutex | Redis (`SET key token NX PX ttl`), ZooKeeper/etcd, with **fencing tokens** |

**Fencing tokens**: a lock with a TTL can expire while its holder is paused (GC, network partition); the holder then writes believing it still owns the lock. The lock service hands out a monotonically increasing token, and the *resource* rejects writes with an older token. Without fencing, a distributed lock is an optimization (fewer duplicates), not a correctness guarantee. (Kleppmann's analysis of Redlock is the classic reference.)

**Architect's view.** Prefer designs that don't need a distributed lock: partition ownership (Kafka consumer groups), database constraints and conditional updates, idempotent operations, CRDTs for counters and sets.

---

## 114. Caches under concurrency: stampedes and single flight

**Cache stampede / thundering herd**: a hot key expires; 1,000 concurrent requests miss at once and all hit the database.

Mitigations:
- **Single flight / request coalescing**: concurrent misses for one key share one load. In one JVM: a map of `CompletableFuture`s (Lab 09 `SingleFlightCache`), or Caffeine's `AsyncLoadingCache`, which does this for you. Across instances: a short distributed lock per key, or accept N loads (one per instance).
- **Refresh-ahead**: refresh before expiry in the background (`refreshAfterWrite`), so readers keep getting the old value.
- **Jittered TTLs** so keys don't expire together.
- **Stale-while-revalidate**: serve stale data while one caller refreshes.
- **Evict failed loads** so an error isn't cached forever (Lab 09 tests this), or cache errors briefly on purpose (negative caching) to protect a struggling backend.

---

## 115. Rate limiting

| Algorithm | Behaviour |
|---|---|
| **Token bucket** | bucket of capacity B refilled at rate R; allows bursts up to B, average R (Lab 09 `TokenBucket`) |
| Leaky bucket | smooth constant output rate; queues or drops bursts |
| Fixed window counter | simple, but allows 2× bursts at window edges |
| Sliding window log / counter | accurate; more memory/computation |

In-JVM limiters (Lab 09, Guava `RateLimiter`, Resilience4j `RateLimiter`, Bucket4j) limit one instance. For a fleet-wide limit, keep the state in Redis (atomic Lua script or Bucket4j's Redis backend) or enforce at the API gateway. Lab 09's limiter keeps its whole state in one immutable record behind an `AtomicReference`, so refill-and-take is a single CAS, and it takes an injected clock so tests never sleep.

---

## 116. Transactions and threads

Spring's `@Transactional` binds the transaction (and its JDBC connection / JPA `EntityManager`) to the **current thread**.

- Work started on another thread (`@Async`, `CompletableFuture.supplyAsync`, `parallelStream`, structured-concurrency forks) runs **outside** the transaction: it can't see uncommitted changes and its writes aren't rolled back with it.
- `EntityManager`/`Session` and JDBC `Connection` are **not thread-safe**: never share them across threads.
- Each concurrent subtask that needs the DB takes its own connection: a request fanning out to 5 parallel queries needs 5 connections, and under load that drains the pool 5× faster (pool deadlock if the parent also holds one while waiting).
- Long transactions hold row locks and connections: do remote calls and slow computation **outside** the transaction.
- Use `@TransactionalEventListener(phase = AFTER_COMMIT)` to trigger async work only after the data is committed.

---

## 117. Spring concurrency features

- **`@Async`**: runs a method on a `TaskExecutor`. Configure a bounded `ThreadPoolTaskExecutor` (or virtual threads); the default before Boot 3.2 could be unbounded. Self-invocation bypasses the proxy (no async). Return `CompletableFuture<T>`; `void` methods need an `AsyncUncaughtExceptionHandler` or failures vanish.
- **`@Scheduled`**: single-threaded scheduler by default, so one slow job delays all others (`spring.task.scheduling.pool.size`). Runs on every instance; add ShedLock for cluster-wide single execution.
- **`TaskDecorator`**: copy MDC/security/tracing context into executor threads (topic 81).
- **Graceful shutdown**: `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase`, and `spring.task.execution.shutdown.await-termination=true` with `await-termination-period`.
- **WebFlux**: never block on Netty event-loop threads (`reactor-netty-http-nio-*`); BlockHound detects it in tests. Move blocking calls to `Schedulers.boundedElastic()`.
- **Virtual threads**: `spring.threads.virtual.enabled=true` (topic 91).

---

## 118. Graceful shutdown in containers

Kubernetes sends `SIGTERM`, waits `terminationGracePeriodSeconds` (default 30 s), then `SIGKILL`.

1. Stop accepting new work: fail readiness probe, stop consumers polling, stop the HTTP connector (a `preStop` sleep of a few seconds lets the load balancer catch up).
2. Finish in-flight work: `shutdown()` + `awaitTermination` per executor, with a budget that fits inside the grace period.
3. Cancel what doesn't finish (`shutdownNow`): tasks must honour interruption.
4. Flush and close: commit offsets, flush buffers, close pools.

Make work **resumable** anyway: SIGKILL, OOM-kill and node failure skip all of this. In-memory queues and fire-and-forget futures are lost on crash; durable work belongs in a broker or an outbox.

---

## 119. Anti-pattern catalogue

| Anti-pattern | Consequence | Instead |
|---|---|---|
| Unbounded queues (`newFixedThreadPool`) | OOM, latency explosion | bounded queue + rejection |
| `supplyAsync` without executor for I/O | common-pool starvation | dedicated executor / virtual threads |
| Swallowing `InterruptedException` | shutdown hangs, cancel doesn't work | propagate or restore the flag |
| `submit()` and ignore the future | silent failures | consume futures / log in `afterExecute` |
| Check-then-act on concurrent maps | duplicates, lost updates | `computeIfAbsent`, `merge` |
| I/O or callbacks while holding a lock | contention, deadlock | open calls; copy state, release, then call |
| Nested locks without global order | deadlock | lock ordering / `tryLock` |
| `ThreadLocal` without `remove()` in pools | data leaks between requests | try/finally `remove()`, `ScopedValue` |
| JVM locks for cluster-wide exclusion | duplicates across instances | DB constraints, optimistic locking, leases + fencing |
| Pooling virtual threads | pointless cap | semaphore on the scarce resource |
| Sleep-based tests | flaky CI | latches, injected clocks, bounded waits |
| `parallelStream()` in request handlers | shared pool contention | sequential, or a bounded executor |
| Timeout on the future but not on the I/O | leaked connections | timeouts at the client/driver |
| Double-checked locking without `volatile` | half-constructed objects | holder idiom |
| Retries at every layer | retry storms | retry at one layer with jitter + budget |

---

## 120. Design review checklist

For any design or PR that introduces concurrency:

**Lifetime**
- [ ] Who owns each thread/task/executor, and who shuts it down?
- [ ] Is every failure observed (future consumed, handler logs, error propagated)?
- [ ] Does cancellation reach the work (interruption honoured, timeouts at the I/O)?
- [ ] Can any task outlive the request or component that started it? Is that intended?

**Shared state**
- [ ] For each shared mutable field: final, volatile, atomic, guarded by which lock, or confined?
- [ ] Are compound operations atomic (no check-then-act across calls)?
- [ ] Is context (transaction, security, MDC, tenant) correct after each thread hop?
- [ ] Is coordination across instances needed, and if so, is it done in the database/broker, not the JVM?

**Capacity**
- [ ] Is every queue bounded, and what happens when it's full?
- [ ] Is every scarce dependency protected by a limit + timeout?
- [ ] Are pool sizes derived from measurements / Little's law, and exported as metrics?
- [ ] Does the overload behaviour (reject, degrade, shed) match the business priority?

**Locks**
- [ ] Global lock order, or no nested locks at all?
- [ ] No I/O or alien calls under a lock?

**Verification**
- [ ] Tests that force contention, assert invariants, are bounded in time and leave no running work?
- [ ] Load test with JFR (contention, pinning, pool saturation) before production?

---

### Interview-style questions to test yourself

1. Why can `volatile int count; count++` lose updates, and give two fixes with different trade-offs.
2. A `ThreadPoolExecutor(10, 100, 60s, new LinkedBlockingQueue<>())` never grows past 10 threads under load. Why?
3. You switched to virtual threads and now see `SQLTransientConnectionException` under load. What happened and what do you change?
4. Explain how `ConcurrentHashMap.computeIfAbsent` can deadlock or throw, and how to cache slow loads safely.
5. `future.cancel(true)` returned true but the work still ran. When is that expected?
6. Design a rate limiter for 20 service instances sharing a 1,000 req/s vendor quota.
7. How do you prove a fix for a deadlock that happens once a week in production?
8. When would you still choose WebFlux over virtual threads in 2026?
9. Why does a distributed lock need fencing tokens? Give the failure sequence.
10. Your p99 latency doubles when you add a sixth replica. Which performance law explains it, and what do you measure?
