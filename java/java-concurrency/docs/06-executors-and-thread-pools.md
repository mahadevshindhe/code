# Level 6 – Executors, Thread Pools and Fork/Join

Topics 56–70. Goal: configure, size, monitor and shut down thread pools deliberately, because the defaults are wrong for servers.

---

## 56. Executor, ExecutorService, ScheduledExecutorService

The Executor framework separates *what* to run (tasks) from *how* (threads, queues, policies).

```
Executor                    execute(Runnable)
 └─ ExecutorService         submit, invokeAll, invokeAny, shutdown, shutdownNow,
     │                      awaitTermination, close() (JDK 19+, AutoCloseable)
     ├─ ThreadPoolExecutor
     ├─ ForkJoinPool
     ├─ ThreadPerTaskExecutor (JDK 21: newVirtualThreadPerTaskExecutor / newThreadPerTaskExecutor)
     └─ ScheduledExecutorService   schedule, scheduleAtFixedRate, scheduleWithFixedDelay
         └─ ScheduledThreadPoolExecutor
```

Program against `ExecutorService`/`Executor` and inject the instance, so you can change the implementation (platform pool → virtual threads) without touching call sites, and pass a direct executor in tests.

---

## 57. Future and Callable

```java
Future<Report> f = pool.submit(() -> buildReport());     // Callable: returns a value, may throw
Report r = f.get(2, TimeUnit.SECONDS);                     // block with a timeout
// throws ExecutionException (cause = task's exception), TimeoutException, InterruptedException, CancellationException

f.cancel(true);          // true = interrupt the running thread (only a request; topic 6)
f.isDone(); f.isCancelled();
f.state();  f.resultNow();  f.exceptionNow();              // JDK 19: non-blocking inspection of a completed future
```

`Future` has no callbacks and no composition: you must block to get the result. `CompletableFuture` (Level 7) fixes that.

**Pitfall.** `get()` without a timeout in request-serving code ties the caller's lifetime to the slowest dependency. A `TimeoutException` ends *your wait* only: call `cancel(true)` if you want the task to stop, and know that it stops only if the task honours interruption.

---

## 58. ThreadPoolExecutor anatomy

```java
new ThreadPoolExecutor(
    corePoolSize,          // threads kept even when idle
    maximumPoolSize,       // upper bound; extra threads only created when the QUEUE IS FULL
    keepAliveTime, unit,   // idle time before non-core threads die (core too, with allowCoreThreadTimeOut)
    workQueue,             // where tasks wait
    threadFactory,         // names, daemon flag, uncaught handler
    rejectedHandler);      // what to do when saturated
```

**The admission algorithm** surprises most people (Lab 06 asserts every step):

```
execute(task):
  1. fewer than core threads running?  → start a new thread with this task
  2. otherwise, queue.offer(task) succeeds? → queued
  3. otherwise, fewer than max threads?  → start a new (non-core) thread
  4. otherwise                           → RejectedExecutionHandler
```

Consequence: with an **unbounded** queue, step 2 always succeeds, so `maximumPoolSize` is **never used**. `new ThreadPoolExecutor(10, 100, ..., new LinkedBlockingQueue<>())` runs at most 10 threads, forever.

Tuning knobs: `prestartAllCoreThreads()`, `allowCoreThreadTimeOut(true)` (lets idle pools shrink to zero), `setCorePoolSize` at runtime, hooks `beforeExecute`/`afterExecute`/`terminated` (good for MDC propagation and timing).

---

## 59. Rejection policies and back-pressure

| Policy | On saturation | When to use |
|---|---|---|
| `AbortPolicy` (default) | throws `RejectedExecutionException` | fail fast; caller maps it to 503/429 |
| `CallerRunsPolicy` | the submitting thread runs the task itself | natural back-pressure: the producer slows down because it's busy |
| `DiscardPolicy` | silently drops the task | almost never; data loss with no signal |
| `DiscardOldestPolicy` | drops the oldest queued task, retries | "latest value wins" streams (sensor readings) |
| custom | e.g. count a metric, then abort; or spill to disk | production |

**Architect's view.** Rejection is a feature. A saturated service that rejects quickly keeps latency bounded for accepted requests and lets the load balancer or client retry elsewhere. A service that queues everything slows down for everyone, then falls over. `CallerRunsPolicy` is great for batch pipelines, but dangerous on a request thread (an HTTP worker suddenly runs a 10 s task) or on a thread that must never block (an event loop).

---

## 60. The Executors factory methods and their hazards

| Factory | Queue / threads | Hazard |
|---|---|---|
| `newFixedThreadPool(n)` | **unbounded** `LinkedBlockingQueue` | queue grows without limit under overload → OOM, huge latency |
| `newSingleThreadExecutor()` | unbounded queue, 1 thread | same; good for strictly sequential work |
| `newCachedThreadPool()` | `SynchronousQueue`, **unbounded threads** | a burst creates thousands of platform threads |
| `newScheduledThreadPool(n)` | unbounded delay queue | periodic tasks that throw stop silently (topic 64) |
| `newWorkStealingPool()` | `ForkJoinPool`, async mode | not for blocking I/O |
| `newVirtualThreadPerTaskExecutor()` | new virtual thread per task, no queue | unbounded *concurrency*: protect scarce resources with a semaphore |

For servers, construct `ThreadPoolExecutor` directly with a bounded queue, a named thread factory and an explicit rejection policy (Lab 06 `BoundedExecutors.newBoundedPool`), or use the framework's configurable executor (Spring's `ThreadPoolTaskExecutor`).

---

## 61. Sizing thread pools

**CPU-bound work:** `threads ≈ cores` (`Runtime.getRuntime().availableProcessors()`, which respects container CPU limits on JDK 10+). An extra thread or so covers page faults; more only adds context switches.

**Blocking/I/O work** (Goetz): `threads = cores × targetUtilization × (1 + waitTime / computeTime)`. 8 cores, 50 ms waiting per 5 ms computing → 8 × 1 × 11 = 88 threads.

**Little's law** cross-check: `threads needed = throughput × latency`. 500 req/s × 0.2 s = 100 concurrent.

**The real limit is usually downstream.** A pool of 200 threads all using a HikariCP pool of 10 connections behaves like 10 threads plus a 190-deep queue in the connection pool, with timeouts. Size the thread pool to the dependency it uses, and give each dependency its own pool or semaphore (bulkheads, topic 70).

Then **measure**: queue depth, active count and task latency under load tests, and adjust. Formulas are a starting point.

---

## 62. Shutdown lifecycle

```
RUNNING ──shutdown()──► SHUTDOWN (no new tasks; queued tasks still run)
   │                        │
   └──shutdownNow()──► STOP (interrupts running; returns never-started tasks)
                            │
                        TIDYING ──terminated()──► TERMINATED (awaitTermination returns true)
```

The two-phase pattern (Lab 06 `BoundedExecutors.shutdownGracefully`):

```java
pool.shutdown();
if (!pool.awaitTermination(30, SECONDS)) {
    List<Runnable> dropped = pool.shutdownNow();   // log/persist what never ran
    if (!pool.awaitTermination(10, SECONDS)) log.error("pool did not terminate");
}
```

**JDK 19+:** `ExecutorService` is `AutoCloseable`. `close()` calls `shutdown()` then waits **without limit** until all tasks finish (it interrupts them only if the closing thread is interrupted):

```java
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    tasks.forEach(executor::submit);
}   // blocks here until every task is done
```

**Pitfalls.**
- Pools that are never shut down keep non-daemon threads alive and prevent JVM exit, or leak threads in redeploys and tests.
- `close()` can wait far longer than an earlier `future.get(timeout)`: a timed-out task is still running, and `close()` waits for it. Cancel what you abandoned.
- Tasks that ignore interruption make `shutdownNow` ineffective.

---

## 63. invokeAll, invokeAny, ExecutorCompletionService

```java
List<Future<Price>> all = pool.invokeAll(tasks, 2, SECONDS);   // waits for all (or cancels the rest at timeout)
Price first = pool.invokeAny(tasks, 1, SECONDS);               // first *successful* result; cancels the others
```

`ExecutorCompletionService` wraps an executor and gives results **in completion order** through a queue: process the fast answers while slow ones are still running (Lab 06 `FirstResult`).

---

## 64. Scheduled executors

```java
ScheduledExecutorService ses = Executors.newScheduledThreadPool(2, namedThreads("sched"));
ses.schedule(this::expire, 30, SECONDS);                       // once
ses.scheduleAtFixedRate(this::poll, 0, 10, SECONDS);           // start-to-start; runs late runs back-to-back
ses.scheduleWithFixedDelay(this::sync, 0, 10, SECONDS);        // end-to-start; no pile-up
```

**Pitfalls.**
- **If a periodic task throws, all its future runs are silently cancelled.** Wrap the body in `try/catch (Exception)` and log.
- Runs of the same periodic task never overlap, but a slow run delays all others on a small pool.
- `java.util.Timer` uses one thread and dies on the first uncaught exception. Don't use it.
- In a cluster, every instance runs the schedule. Use ShedLock, Quartz clustering or a leader election when the job must run once.

---

## 65. Fork/Join and work stealing

`ForkJoinPool` is built for **divide-and-conquer** CPU work: tasks split into subtasks, which split again (Lab 06 `ParallelSum`).

```java
protected Long compute() {
    if (size <= THRESHOLD) return sequential();
    left.fork();                             // push to this worker's deque
    long r = right.compute();                // do the other half ourselves
    return left.join() + r;                  // join: may run other tasks while waiting
}
```

**Work stealing**: each worker has its own deque. It pushes and pops at one end (LIFO, cache-friendly); idle workers *steal* from the other end (FIFO, the larger, older tasks). There is little contention and good load balancing without a central queue.

Rules: pick a threshold so leaves take ~10–100 µs; fork one half and compute the other; don't block in tasks (topic 67); use `RecursiveTask<V>` for results, `RecursiveAction` for none, `CountedCompleter` for advanced async completion.

---

## 66. Parallel streams and the common pool

`list.parallelStream()` splits the source with a `Spliterator` and runs on **`ForkJoinPool.commonPool()`**, which has `cores - 1` threads, shared by the whole JVM: every parallel stream, `CompletableFuture.supplyAsync` without an executor, and `ConcurrentHashMap` bulk ops.

When parallel streams help: large data (rule of thumb N × cost-per-element > 10,000 operations), splittable sources (arrays, `ArrayList`, `IntStream.range`; not `LinkedList` or `Stream.iterate`), CPU-bound stateless operations, cheap merges.

**Pitfalls.**
- Blocking I/O inside a parallel stream starves the common pool for the whole JVM.
- Side effects into non-thread-safe collections (`forEach(list::add)`): use collectors.
- In a web server, all requests share the same few common-pool threads: parallel streams per request rarely improve throughput.
- Custom pool: run it from inside `myPool.submit(() -> list.parallelStream()...)`. This works but is an implementation detail. Or set `-Djava.util.concurrent.ForkJoinPool.common.parallelism=N`.

**JDK 24: `Gatherers.mapConcurrent(maxConcurrency, fn)`** runs a mapping function on virtual threads with a concurrency limit, preserving order. It's the right tool for "call this service for each element, at most 16 at a time" inside a stream:

```java
List<Price> prices = skus.stream()
        .gather(Gatherers.mapConcurrent(16, priceClient::fetch))
        .toList();
```

---

## 67. ManagedBlocker

If a Fork/Join task *must* block, wrap the blocking in `ForkJoinPool.managedBlock(blocker)`: the pool may start a compensating thread so parallelism doesn't drop. `CompletableFuture.join()` and some JDK internals do this. It's a mitigation; the fix is to keep blocking work off Fork/Join pools.

---

## 68. Exceptions in pools: execute vs submit

| | `execute(runnable)` | `submit(task)` |
|---|---|---|
| Exception goes to | the thread's `UncaughtExceptionHandler`; the worker thread dies and is replaced | captured in the `Future` |
| You see it if | a handler logs it (default: stderr) | you call `get()` |

The classic production bug: `pool.submit(() -> doWork())`, nobody keeps the future, `doWork` throws, and nothing is ever logged (Lab 06 `submitSwallowsExceptionsUntilGetIsCalled`). Fixes: always consume futures; wrap tasks in a logging decorator; or override `afterExecute(Runnable r, Throwable t)` and unwrap `Future` results there.

---

## 69. Monitoring pools

`ThreadPoolExecutor` exposes: `getPoolSize`, `getActiveCount`, `getQueue().size()`, `getCompletedTaskCount`, `getLargestPoolSize`, and the remaining queue capacity. Export them (Micrometer's `ExecutorServiceMetrics` does this) and alert on:

- **queue depth** steadily growing → consumers are slower than producers;
- **active == max** for long periods → saturated;
- **rejections > 0** → shedding load (expected under spikes, an incident if constant);
- **task wait time** (submit → start), measured with a wrapper: the best saturation signal.

`ForkJoinPool` exposes `getStealCount`, `getQueuedTaskCount`, `getActiveThreadCount`.

---

## 70. Bulkheads with pools

A **bulkhead** isolates resources so that one slow dependency can't consume all threads. If every outbound call shares one 200-thread pool and the payment provider hangs, payment calls soon occupy all 200 threads, and checkout, search and health checks fail with it.

```
            ┌────────────── payments pool (20 threads, queue 50) ──► payment API
request ────┼────────────── catalog pool  (40 threads, queue 200) ─► catalog DB
            └────────────── email pool    (5 threads,  queue 1000) ─► SMTP
```

Implementations: separate `ThreadPoolExecutor`s (isolation of threads and queues), or semaphores per dependency (cheaper; the natural choice with virtual threads). Resilience4j provides both (`ThreadPoolBulkhead`, `Bulkhead`). Combine with timeouts and circuit breakers (topic 111).
