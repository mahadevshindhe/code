# Level 9 – Testing, Debugging and Performance

Topics 95–106. Goal: make concurrency bugs reproducible, find them in production, and measure before optimizing.

---

## 95. Why concurrency bugs are hard

- They depend on **timing**: core count, load, GC pauses, JIT compilation state, CPU architecture (x86 vs ARM).
- They are **rare**: a race that fails once in 10 million operations shows up daily in production and never in CI.
- **Observation changes them** (Heisenbugs): adding a log line adds a lock (the logger's) and memory barriers, which hides the bug.
- A test that passes proves the bug didn't occur *this time*.

So: prefer designs that are safe by construction (immutability, confinement, j.u.c building blocks), and write tests that *force* the interesting interleavings.

---

## 96. Writing deterministic concurrent tests

Techniques used throughout the labs:

1. **Coordinate with latches, not sleeps.** A start latch releases all threads at once to maximize contention; a "reached here" latch proves a thread is at a specific point before the test acts (Lab 03 `tryTransferGivesUpWhenLockIsHeld`).
2. **Force the interleaving.** To test a deadlock fix, first reproduce the deadlock deterministically: each thread takes lock 1, both meet at a latch, then both go for lock 2 (Lab 03).
3. **Check invariants, not exact sequences**: money is conserved, nothing is lost or duplicated (Lab 04 `TreiberStack`), peak concurrency ≤ limit (Lab 08).
4. **Bound everything.** `@Timeout` on every test, timed `await`, `join(timeout)`. A hanging test is a failed test, not a stuck CI job.
5. **Leave nothing running.** Shut down executors, release blocked tasks in `@AfterEach` (Lab 07), use try-with-resources executors.
6. **Inject time.** Pass a clock (`LongSupplier nanoClock`, `java.time.Clock`) so time-based logic is tested by advancing a fake clock, not by sleeping (Lab 09 `TokenBucket`).
7. **Inject the executor.** Tests can pass a same-thread executor (`Runnable::run`) for logic tests, and a real pool for concurrency tests.
8. **Repeat.** `@RepeatedTest(100)` for code with races, run on a machine with many cores. For assertions about eventual state, Awaitility (`await().atMost(2, SECONDS).until(...)`) beats hand-written polling.
9. **Wait for thread states** with a bounded poll of `Thread.getState()` (Lab 01 `ThreadStates.awaitState`).

---

## 97. jcstress

**OpenJDK jcstress** is the harness for memory-model-level tests: it runs tiny actor methods concurrently billions of times across many JVM modes and reports each observed outcome as ACCEPTABLE, ACCEPTABLE_INTERESTING or FORBIDDEN.

```java
@JCStressTest
@Outcome(id = "1, 1", expect = ACCEPTABLE, desc = "both saw the other's write")
@Outcome(id = {"0, 1", "1, 0"}, expect = ACCEPTABLE, desc = "one ran first")
@Outcome(id = "0, 0", expect = ACCEPTABLE_INTERESTING, desc = "store→load reordering")
@State
public class DekkerTest {
    int x, y;                     // make these volatile and 0, 0 becomes FORBIDDEN
    @Actor public void a1(II_Result r) { x = 1; r.r1 = y; }
    @Actor public void a2(II_Result r) { y = 1; r.r2 = x; }
}
```

Use it when you write lock-free code, use weaker `VarHandle` modes, or need to convince a reviewer that a "benign race" really is benign. Run it on ARM as well as x86.

---

## 98. JMH: microbenchmarks done right

Hand-written timing loops lie: JIT warm-up, dead-code elimination, constant folding, on-stack replacement. **JMH** handles these.

```java
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput) @OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5) @Measurement(iterations = 5) @Fork(2)
public class CounterBench {
    AtomicLong atomic = new AtomicLong();
    LongAdder adder = new LongAdder();

    @Benchmark @Threads(8) public long atomic() { return atomic.incrementAndGet(); }
    @Benchmark @Threads(8) public void adder()  { adder.increment(); }
}
```

`@Threads(n)` and `@Group` let you benchmark contention. Return values or use `Blackhole.consume` to stop dead-code elimination. Benchmark with realistic thread counts and data sizes, then confirm the gain in a system-level load test: microbenchmark wins often vanish under real conditions.

---

## 99. Thread dumps

```bash
jcmd <pid> Thread.print -l                     # all platform threads, with lock info (-l: j.u.c locks too)
jstack -l <pid>                                # same, older tool
kill -3 <pid>                                  # dump to the process's stdout
jcmd <pid> Thread.dump_to_file -format=json /tmp/threads.json   # JDK 21+: includes virtual threads
```

Reading a dump:
- Group threads by state and top frame. 180 threads `WAITING` in `HikariPool.getConnection` = connection-pool starvation. 50 threads `BLOCKED` on the same monitor = a lock hot-spot; find the owner (`- locked <0x...>`).
- "Found one Java-level deadlock" appears at the end when there is one.
- Take **3 dumps ~5 s apart**: a thread stuck in the same frame every time is stuck; one that moves is just busy.
- Virtual threads don't appear in `Thread.print` (there may be millions); use the JSON dump, which groups them by their structured-concurrency scope or executor.
- Tools: fastThread.io, IntelliJ's thread dump analyser, JDK Mission Control.

---

## 100. Java Flight Recorder

Always-on, low-overhead (≈1–2%) profiling built into the JVM:

```bash
java -XX:StartFlightRecording=duration=0,filename=app.jfr,settings=profile ...
jcmd <pid> JFR.start name=load settings=profile
jcmd <pid> JFR.dump name=load filename=load.jfr
jfr print --events jdk.JavaMonitorEnter load.jfr
```

Concurrency-relevant events:

| Event | Shows |
|---|---|
| `jdk.JavaMonitorEnter` | threads blocked entering `synchronized` (lock contention), with the lock class and owner |
| `jdk.JavaMonitorWait` | `Object.wait` durations |
| `jdk.ThreadPark` | j.u.c lock/condition waits (`LockSupport.park`) |
| `jdk.VirtualThreadPinned` | pinned virtual threads with stack trace |
| `jdk.VirtualThreadSubmitFailed` | virtual-thread scheduling failures |
| `jdk.ThreadStart` / `jdk.ThreadEnd` | thread churn, leaks |
| `jdk.ExecutionSample` | CPU profile |

Open recordings in JDK Mission Control: the "Lock Instances" and "Threads" pages give contention at a glance.

---

## 101. Programmatic deadlock and stall detection

`ThreadMXBean.findDeadlockedThreads()` detects cycles over both monitors and `AbstractOwnableSynchronizer`s (Lab 03 `DeadlockDetector`). Expose it as a health indicator or a periodic check that logs a full dump. `ThreadMXBean.getThreadInfo(ids, true, true)` gives lock owner and stack for every thread, enough to build your own watchdog that alerts when a thread hasn't progressed for N seconds.

---

## 102. Static analysis and annotations

- Document policies with annotations: `@ThreadSafe`, `@NotThreadSafe`, `@Immutable`, `@GuardedBy("lock")` (from `jcip-annotations` or Error Prone's `com.google.errorprone.annotations.concurrent`).
- **Error Prone** checks `@GuardedBy` usage (`GuardedBy` checker), `FutureReturnValueIgnored`, `DoubleCheckedLocking`, `SynchronizeOnNonFinalField`, `ThreadPriorityCheck`...
- **SpotBugs** flags inconsistent synchronization (`IS2_INCONSISTENT_SYNC`), DCL, `wait` not in a loop, `notify` instead of `notifyAll`, static `DateFormat` fields.
- **IntelliJ inspections** catch many of the same at edit time.

Make the analysis part of the build (Error Prone as a compiler plugin), so concurrency rules aren't left to reviewers alone.

---

## 103. Diagnosing contention

Symptoms: throughput flat or falling as load (or cores) rise; CPU not saturated; latency rising. Steps:

1. JFR `jdk.JavaMonitorEnter` / `jdk.ThreadPark` with high total duration → which lock, which call site.
2. Thread dumps: many threads `BLOCKED` on one monitor or parked on one `ReentrantLock`.
3. async-profiler in lock mode (`-e lock`) for a flame graph of contention.
4. Fix with topic 29: shrink the critical section, stripe, replace with CHM/atomics/LongAdder, use immutable snapshots, or shard by key.

A classic culprit: a shared, synchronized logger appender, `Hashtable`, or a `synchronized` singleton facade in a hot path.

---

## 104. Pool starvation and thread leaks

**Thread-starvation deadlock**: tasks in a bounded pool submit sub-tasks to the *same* pool and block on their results. When all threads are parents waiting for children, and the children sit in the queue, nothing ever runs.

```java
pool.submit(() -> {
    Future<X> child = pool.submit(this::subTask);   // same pool
    return child.get();                             // with a full pool, waits forever
});
```

Fixes: separate pools per stage, non-blocking composition (`thenCompose`), Fork/Join (designed for this), or virtual threads (no thread limit; the limit moves to whatever you explicitly bound).

**Common-pool starvation**: blocking calls inside parallel streams or default `CompletableFuture.supplyAsync`. Symptom: unrelated parallel code in the JVM slows to a crawl.

**Thread leaks**: thread count growing over time (`jvm.threads.live` metric). Causes: executors created per request and never shut down, `newCachedThreadPool` under bursts, libraries creating threads per client instance (HTTP clients, schedulers). Find the creators by thread name in dumps, or with JFR `jdk.ThreadStart` stack traces. Another reason to always name threads.

---

## 105. Observability for concurrent systems

Metrics to export for every pool, queue and limiter:
- **Utilization**: active / max threads or permits.
- **Saturation**: queue depth, waiters on semaphores and connection pools (`hikaricp.connections.pending`), time spent waiting.
- **Errors**: rejections, timeouts, interrupted tasks.
- **Latency** split into queue wait + execution time.

This is the USE method (Utilization, Saturation, Errors) applied to every resource. In logs, include the thread name and a correlation/trace ID propagated across thread hops (topic 81), or async logs are unreadable.

---

## 106. Performance models: Amdahl, USL, Little

- **Amdahl** (topic 1): serial fraction caps speed-up.
- **Universal Scalability Law** (Gunther): `C(N) = N / (1 + α(N−1) + βN(N−1))`. α = contention (serialization), β = **coherency** cost (crosstalk: cache-line bouncing, distributed coordination). With β > 0, throughput *drops* past a peak: adding threads or nodes makes things worse. Fit α and β from load tests at several concurrency levels to find the peak.
- **Little** (topic 1): concurrency = throughput × latency. If latency rises at fixed throughput, the number of in-flight requests (threads, connections, memory) rises with it, which is how slow dependencies exhaust pools.

**Architect's view.** Capacity planning is: measure throughput vs concurrency, find the knee, set admission limits (pool sizes, semaphores, rate limits) at or just below it, and shed load beyond it.
