# 02. Thread Dumps

A thread dump is a snapshot of every thread's stack and the locks it holds or waits for.
It answers "what is the application doing **right now**?" and is the first thing to take
when a service hangs, is slow, or burns CPU.

## Taking a thread dump

```bash
jcmd <pid> Thread.print            # recommended
jcmd <pid> Thread.print -l         # + java.util.concurrent locks (ReentrantLock etc.) owned
jcmd <pid> Thread.print -e         # + extended info
jstack -l <pid>                    # equivalent, older tool
kill -3 <pid>                      # SIGQUIT: dump goes to the JVM's stdout (container log); works when attach is disabled

# Virtual threads (JDK 21+): jstack/Thread.print show ONLY platform threads
jcmd <pid> Thread.dump_to_file -format=json /tmp/threads.json
jcmd <pid> Thread.dump_to_file /tmp/threads.txt
```

From code (e.g. a `/admin/threads` endpoint or a watchdog):
`ManagementFactory.getThreadMXBean().dumpAllThreads(true, true)` and
`findDeadlockedThreads()`.

**Rule: take 3 dumps, 5-10 seconds apart.** One dump is a photo; you cannot tell a
thread that is stuck from one that just happened to be there. A stack that is identical
across all three dumps is stuck (or spinning).

## Reading one thread

```
"orders-1" #27 [31092] prio=5 os_prio=0 cpu=15.62ms elapsed=10.98s tid=0x0000021e49fe9070 nid=31092 waiting on condition
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@26.0.1/Native Method)
	- parking to wait for  <0x00000007044caa88> (a java.util.concurrent.FutureTask)
	at java.util.concurrent.FutureTask.get(java.base@26.0.1/FutureTask.java:192)
	at com.jdktools.threads.PoolStarvationDemo.placeOrder(PoolStarvationDemo.java:57)
```

| Field | Meaning | Use |
|---|---|---|
| `"orders-1"` | Thread name | **Name your threads/pools.** `pool-7-thread-3` tells you nothing |
| `cpu=15.62ms` | CPU time consumed by this thread | Compare across dumps to find the CPU hog |
| `elapsed=10.98s` | Wall time since thread start | cpu ≈ elapsed means it never rests |
| `nid=31092` | Native OS thread id (decimal on Windows, `0x..` hex on Linux) | Match with `top -H` |
| `State` | See below | |
| `- locked <0x..>` / `- waiting to lock <0x..>` | Monitor (synchronized) held / wanted | Find who blocks whom |
| `- parking to wait for <0x..>` | Waiting on a j.u.c. object (lock, future, queue) | |

### Thread states

| State | Meaning | Typical cause |
|---|---|---|
| `RUNNABLE` | Running on CPU **or** blocked in native I/O (socket read) | Busy loop, heavy compute, or waiting on network |
| `BLOCKED (on object monitor)` | Waiting to enter a `synchronized` block | Lock contention, deadlock |
| `WAITING (parking)` / `(on object monitor)` | Waiting indefinitely: `park`, `wait()`, `join()`, `Future.get()` | Idle pool worker (normal) or starvation |
| `TIMED_WAITING` | Same, with timeout: `sleep`, `poll(timeout)` | Usually normal |

Idle pool threads in `WAITING` on `LinkedBlockingQueue.take` are **healthy**. Learn what
"normal" looks like for your app by dumping it when it is fine.

---

## Problem 1: The application hangs (deadlock)

**Symptom.** Requests time out. CPU 0%. No exception, nothing in the logs.

**Reproduce.** [`DeadlockDemo`](src/main/java/com/jdktools/threads/DeadlockDemo.java): two
transfers lock accounts in opposite order.

```bash
java -cp target/classes com.jdktools.threads.DeadlockDemo
jcmd <pid> Thread.print
```

**Evidence.** The JVM detects monitor deadlocks itself and appends this to the dump:

```
Found one Java-level deadlock:
=============================
"transfer-A-to-B":
  waiting to lock monitor 0x000002ccdba9d1f0 (object 0x0000000704497f58, a com.jdktools.threads.DeadlockDemo$Account),
  which is held by "transfer-B-to-A"
"transfer-B-to-A":
  waiting to lock monitor 0x000002ccdba9d570 (object 0x0000000704497f40, a com.jdktools.threads.DeadlockDemo$Account),
  which is held by "transfer-A-to-B"

Java stack information for the threads listed above:
"transfer-A-to-B":
	at com.jdktools.threads.DeadlockDemo.transfer(DeadlockDemo.java:38)
	- waiting to lock <0x0000000704497f58> (a com.jdktools.threads.DeadlockDemo$Account)
	- locked <0x0000000704497f40> (a com.jdktools.threads.DeadlockDemo$Account)
```

**Fix.** Acquire locks in one global order (lower account id first). Other options:
`ReentrantLock.tryLock(timeout)` with back-off, or redesign so one lock is enough
(single-writer, database row locks in a consistent order, optimistic concurrency).

```bash
java -cp target/classes com.jdktools.threads.DeadlockDemo fixed   # Done. A=100000 B=100000
```

**Architect note.** The same bug happens across systems where no thread dump can see it:
two services each holding a DB row lock and calling the other, or distributed locks
taken in different order. Define lock ordering as a design rule, not a code-review hope.

---

## Problem 2: 100% CPU with no traffic (busy spin)

**Symptom.** One core pinned at 100% even at night. In Kubernetes, CPU throttling makes
real requests slow.

**Reproduce.** [`HotCpuDemo`](src/main/java/com/jdktools/threads/HotCpuDemo.java): a poller
loops on `ConcurrentLinkedQueue.poll()` which returns `null` immediately.

**Find the hot thread.**

Option A, portable: take two dumps and compare `cpu=`:

```
"order-poller" ... cpu=3218.75ms elapsed=9.65s  ... runnable
   java.lang.Thread.State: RUNNABLE
	at com.jdktools.threads.HotCpuDemo.spinningPoller(HotCpuDemo.java:43)
"order-poller" ... cpu=5093.75ms elapsed=13.67s ... runnable      # +1.9 s CPU in 4 s, same line
```

Option B, Linux:

```bash
top -H -p <pid>                 # hottest thread id, e.g. 18732
printf '%x\n' 18732             # 492c -> look for nid=0x492c in the dump
```

JFR (`jfr view hot-methods`, see [06](06-jfr-and-profiling.md)) gives the same answer
aggregated over time and is better when the hot code moves around.

**Fix.** Block instead of spinning: `BlockingQueue.take()` parks the thread (0% CPU) until
work arrives. Spinning is only acceptable for very short waits (`Thread.onSpinWait()` in a
bounded loop), never as an idle strategy.

---

## Problem 3: Service stops responding, no deadlock reported (pool starvation)

**Symptom.** Throughput drops to zero under load. `jstack` reports **no** deadlock.

**Reproduce.** [`PoolStarvationDemo`](src/main/java/com/jdktools/threads/PoolStarvationDemo.java):
order tasks on a 2-thread pool submit a price lookup to the **same** pool and wait for it.

**Evidence.** Every worker of the pool waits on a `FutureTask` from the same method:

```
"orders-1" ... cpu=15.62ms elapsed=10.98s ... waiting on condition
   java.lang.Thread.State: WAITING (parking)
	- parking to wait for  <0x00000007044caa88> (a java.util.concurrent.FutureTask)
	at java.util.concurrent.FutureTask.get(java.base@26.0.1/FutureTask.java:192)
	at com.jdktools.threads.PoolStarvationDemo.placeOrder(PoolStarvationDemo.java:57)
"orders-2" ... (identical)
```

The lookups are in the pool's queue, but no thread is free to run them. This is a
deadlock through a **resource** (pool slots), so the JVM's deadlock detector, which only
understands locks, cannot see it.

The same shape appears with: JDBC connection pools (a transaction needs a second
connection), HTTP client pools, `parallelStream()` inside `ForkJoinPool.commonPool()` tasks,
and `@Async` methods calling other `@Async` methods on the same executor.

**Fix.** Bulkheads: one pool per dependency (`orders`, `prices`), or non-blocking
composition (`CompletableFuture.thenCompose`), or virtual threads (blocking is cheap and
there is no fixed pool to exhaust, but downstream limits still need a `Semaphore`).

---

## Problem 4: Does not scale with more cores (lock contention)

**Symptom.** Adding cores or threads does not increase throughput; CPU is not saturated.

**Reproduce.** [`LockContentionDemo`](src/main/java/com/jdktools/threads/LockContentionDemo.java):
8 threads increment a counter through one `synchronized` method.

**Evidence.** Most threads are `BLOCKED` on the **same address**; one holds it:

```
"metrics-worker-0" ... waiting for monitor entry
   java.lang.Thread.State: BLOCKED (on object monitor)
	at com.jdktools.threads.LockContentionDemo$SynchronizedCounter.increment(LockContentionDemo.java:36)
	- waiting to lock <0x000000070449c6c0> (a com.jdktools.threads.LockContentionDemo$SynchronizedCounter)
"metrics-worker-1" ...
	- locked <0x000000070449c6c0> (a com.jdktools.threads.LockContentionDemo$SynchronizedCounter)
"metrics-worker-2" ...
	- waiting to lock <0x000000070449c6c0> ...
```

Quantify it with JFR: `jfr view contention-by-site rec.jfr` ranks monitors by total
blocked time (event `jdk.JavaMonitorEnter`, enabled with `settings=profile`).

**Fix.** `LongAdder` (striped counter). Measured on 8 threads x 20M increments:

| Version | Time |
|---|---|
| `synchronized` counter | 37.6 s |
| `LongAdder` | 12.5 s |

General options: shrink the critical section, lock striping, `ConcurrentHashMap.merge`,
immutable snapshots + copy-on-write, `StampedLock` for read-mostly data, or per-thread
accumulation then merge.

---

## Problem 5: Virtual threads hiding from jstack

**Symptom.** A virtual-thread based service (Spring Boot with
`spring.threads.virtual.enabled=true`, Helidon, plain `newVirtualThreadPerTaskExecutor`)
times out, but `jstack` shows only a few dozen threads, all idle.

**Reproduce.** [`VirtualThreadDumpDemo`](src/main/java/com/jdktools/threads/VirtualThreadDumpDemo.java):
10,000 virtual threads queue on one `ReentrantLock` held across a slow call.

**Evidence.**

| Tool | Threads seen |
|---|---|
| `jstack <pid>` | 37 (platform threads only) |
| `jcmd <pid> Thread.dump_to_file -format=json vt.json` | 10,000+ (9,997 `"virtual": true`) |

The plain-text form shows the lock and even its owner:

```
#37 "" virtual WAITING 2026-12-13T15:36:47.505301900Z
    at java.base/java.lang.VirtualThread.park(VirtualThread.java:760)
    - parking to wait for <java.util.concurrent.locks.ReentrantLock$NonfairSync@f93d625>, owner #36
    at java.base/java.util.concurrent.locks.LockSupport.park(LockSupport.java:221)
```

The JSON groups threads by **thread container** (each executor / structured scope), so
you can count how many threads each executor holds. Analyse it with `jq`:

```bash
jq '[.threadDump.threadContainers[] | {container, n: (.threads|length)}]' vt.json
```

**Pinning.** A virtual thread that cannot unmount from its carrier ("pinned") blocks the
carrier. Since JDK 24 (JEP 491) `synchronized` no longer pins; native frames and some class
initializers still do. Find it with JFR event `jdk.VirtualThreadPinned`:
`jfr view pinned-threads rec.jfr`.

**Fix.** Do not hold a lock across I/O. Limit concurrency toward a slow dependency with a
`Semaphore` sized to what the dependency can take.

---

## Tools that read thread dumps for you

- **fastThread.io**, **IBM TMDA**, **JDK Mission Control** (from a JFR file) group identical
  stacks and highlight blocking chains. Useful when a dump has 2,000 threads.
- Quick shell triage:

```bash
grep 'java.lang.Thread.State' dump.txt | sort | uniq -c | sort -rn     # state histogram
grep -A3 'BLOCKED' dump.txt | grep 'waiting to lock' | sort | uniq -c   # hottest monitors
```

## Architect checklist

- [ ] Every executor has a **named** thread factory (`Thread.ofPlatform().name("orders-", 1)`).
- [ ] No pool thread blocks on work submitted to the same pool.
- [ ] Each remote dependency has its own bounded pool or semaphore (bulkhead) and a timeout.
- [ ] Lock ordering is documented where more than one lock is taken.
- [ ] Runbook says "3 thread dumps, 5 s apart" and, for virtual threads, `Thread.dump_to_file`.
- [ ] Liveness probes do not restart a hung pod before someone (or a script) captured dumps.
