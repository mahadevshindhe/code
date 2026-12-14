# Level 1 – Foundations

Topics 1–10. Goal: know what a thread is, what it costs, how it starts and stops, and the vocabulary used in every later level.

---

## 1. Concurrency vs parallelism, and why we bother

- **Concurrency**: structuring a program as independent tasks whose lifetimes overlap. It's about *dealing with* many things at once (10,000 open HTTP requests, most of them waiting on I/O).
- **Parallelism**: running work *simultaneously* on several cores to finish one job sooner (sorting a 1 GB array on 16 cores).

A web server is concurrent even on one core. A parallel sort is pointless on one core.

Two laws set the ceiling:

**Amdahl's law** (speed-up of a fixed job): with serial fraction `s` and `N` cores, `speedup = 1 / (s + (1 - s) / N)`. With 10% serial work, the best you will ever get is 10×, whatever N is. Every lock, every shared counter, every `synchronized` block is serial fraction.

**Little's law** (steady-state queues): `L = λ × W`. Requests in the system = arrival rate × time in system. At 2,000 req/s and 50 ms per request you have 100 requests in flight. That's how many threads (or connections, or permits) you need, and it's the starting point for pool sizing (topic 61).

**Architect's view.** Decide first whether the workload is **CPU-bound** (parallelism helps up to core count) or **I/O-bound** (concurrency helps; the limit is the downstream resource). Most enterprise services are I/O-bound, which is why virtual threads (Level 8) matter more to them than Fork/Join does.

**Pitfalls.** Adding threads to a CPU-bound job beyond the core count only adds context switches. Adding threads to an I/O-bound job beyond what the database accepts only moves the queue into the database.

---

## 2. Processes, OS threads and the cost of a thread

| | Process | Platform thread | Virtual thread (JDK 21+) |
|---|---|---|---|
| Memory | Own address space | Shares heap; own stack (default 512 KB–1 MB reserved, `-Xss`) | Stack is heap objects, grows/shrinks, a few hundred bytes when idle |
| Scheduled by | OS | OS (1:1 with a kernel thread) | JVM, onto a small pool of carrier platform threads |
| Creation cost | ms | ~tens of µs + kernel call | ~1 µs, plain allocation |
| Practical count | tens–hundreds | thousands | millions |
| Blocking I/O | blocks the process thread | blocks the kernel thread | unmounts; carrier is freed |

A **context switch** (saving registers, switching stacks, often cold caches/TLB) costs a few microseconds. That's cheap once, expensive 100,000 times per second.

**Architect's view.** "Thread-per-request" was limited by platform-thread cost, which pushed the industry towards async/reactive code. Virtual threads restore thread-per-request at high concurrency. Choose the model on code clarity and team skill, then size the scarce resources.

---

## 3. Creating threads: Thread, Runnable, Callable, Thread.Builder

```java
// Classic
Thread t = new Thread(() -> System.out.println("hi"), "worker-1");
t.start();                    // start(), not run(): run() just calls the method on *this* thread

// JDK 21 builders: one API for platform and virtual threads
Thread p = Thread.ofPlatform().name("io-", 0).daemon(false).start(task);   // names io-0, io-1...
Thread v = Thread.ofVirtual().name("req-", 0).start(task);
ThreadFactory f = Thread.ofVirtual().name("req-", 0).factory();
Thread.startVirtualThread(task);

// Runnable has no result and no checked exceptions; Callable has both
Runnable r = () -> doWork();
Callable<Integer> c = () -> compute();   // run through an ExecutorService (Level 6)
```

**Architect's view.** In application code, creating raw threads is almost always wrong: you lose lifecycle management, error reporting and limits. Use an `ExecutorService` (Level 6), a `StructuredTaskScope` (Level 8) or the framework's executor. Raw threads are for infrastructure (a dedicated event loop, a single background flusher).

**Pitfalls.**
- Calling `run()` instead of `start()`. It compiles, works, and is sequential.
- Unnamed threads (`Thread-17`, `pool-3-thread-2`) make thread dumps useless. Always name them.
- Extending `Thread` couples the task to the mechanism. Implement `Runnable`/`Callable` instead.

---

## 4. Thread lifecycle and states

```
        start()
 NEW ───────────► RUNNABLE ◄───────────────────────────────┐
                   │   │  │                                  │
   synchronized    │   │  │ wait() / join() / park()         │ notify / unpark /
   (monitor held   │   │  │ / LockSupport.park               │ lock released /
    by another)    ▼   │  ▼                                  │ timeout / interrupt
                BLOCKED│  WAITING ───────────────────────────┤
                       │  TIMED_WAITING (sleep, wait(ms),    │
                       │   join(ms), parkNanos) ─────────────┘
                       ▼ run() returns or throws
                   TERMINATED
```

- `RUNNABLE` in Java means "runnable or running", including a thread blocked inside a native socket read. A thread dump that shows 200 `RUNNABLE` threads in `SocketInputStream.read` is 200 threads waiting on the network.
- `BLOCKED` is only for entering a `synchronized` monitor. Waiting on a `ReentrantLock` shows as `WAITING` (parked), because j.u.c locks are built on `LockSupport.park`.

Lab 01 puts a thread into each state and asserts it.

---

## 5. join, sleep, yield

- `t.join()` waits until `t` terminates. **It creates a happens-before edge**: everything `t` wrote is visible to the joiner afterwards (topic 12). Always prefer `join(timeout)` in production code.
- `Thread.sleep(ms)` / `Thread.sleep(Duration)` pauses without releasing any lock you hold.
- `Thread.yield()` is a scheduler hint with no guarantee. Don't build anything on it. `Thread.onSpinWait()` (topic 40) is the right hint inside spin loops.

**Pitfall.** `sleep` in a loop to "wait for something to happen" is polling: slow to react and wasteful. Use a latch, a future, a condition or a queue.

---

## 6. Interruption: cooperative cancellation

Java has no safe way to kill a thread (`Thread.stop` throws `UnsupportedOperationException` on modern JDKs). Instead, one thread *asks* another to stop: `t.interrupt()` sets the target's interrupt flag. The target is responsible for noticing.

- Blocking methods (`sleep`, `wait`, `join`, `BlockingQueue.take`, `Future.get`, `lockInterruptibly`, `Condition.await`, interruptible channels) **throw `InterruptedException` and clear the flag**.
- Loops doing CPU work must check `Thread.currentThread().isInterrupted()`.
- `Thread.interrupted()` (static) *reads and clears* the flag. Use it only when you are about to handle the interrupt.
- Blocking `java.io` socket reads are *not* interruptible on platform threads. Close the socket or use timeouts. (On virtual threads, interrupting a thread blocked on socket I/O does unblock it.)

The rules for handling `InterruptedException`:

```java
// 1. Best: propagate it. Declare `throws InterruptedException`.
void process() throws InterruptedException {
    item = queue.take();
}

// 2. If you can't (Runnable.run, a lambda), restore the flag and exit.
public void run() {
    try {
        while (!Thread.currentThread().isInterrupted()) {
            handle(queue.take());
        }
    } catch (InterruptedException e) {
        Thread.currentThread().interrupt();   // let the owner (pool/framework) see it
    }
}

// 3. Never this:
catch (InterruptedException e) { /* ignore */ }   // swallows a shutdown request
```

**Architect's view.** Interruption is the backbone of cancellation for executors (`shutdownNow`, `Future.cancel(true)`), structured concurrency and timeouts. Code that swallows interrupts makes graceful shutdown hang and makes `cancel` lie. Interruption is a *request*: a timeout or cancel ends your wait, it does not prove the remote side effect stopped.

**Pitfalls.**
- Swallowing `InterruptedException`, or wrapping it in a `RuntimeException` without restoring the flag.
- Only the thread's *owner* should decide what interruption means. A library should propagate it, not exit the thread.

---

## 7. Daemon threads, priorities, names, groups

- **Daemon** threads don't keep the JVM alive; the JVM exits when only daemon threads remain, abandoning them mid-flight (no `finally` blocks run). Virtual threads are always daemon. Use daemon only for work you are happy to lose (a cache refresher), never for writes.
- **Priorities** (1–10) are hints that most OS schedulers ignore or flatten. Don't use them for correctness.
- **Names** cost nothing and save hours in incident analysis: `orders-db-3` beats `pool-7-thread-3`.
- **ThreadGroup** is legacy. Ignore it.

---

## 8. Uncaught exception handlers

When `run()` throws, the thread dies and the exception goes to, in order: the thread's own handler, its `ThreadGroup`, then `Thread.getDefaultUncaughtExceptionHandler()`, which by default prints to stderr.

```java
Thread.setDefaultUncaughtExceptionHandler((t, e) ->
        log.error("Uncaught exception in {}", t.getName(), e));

Thread.ofPlatform().uncaughtExceptionHandler(handler).start(task);
```

**Pitfall.** Tasks given to `ExecutorService.submit(...)` **never** reach the handler: the exception is captured in the `Future` and lost if nobody calls `get()` (topic 68). Set a default handler in every service's `main` so stray thread deaths are at least logged.

---

## 9. ThreadLocal and InheritableThreadLocal

A `ThreadLocal<T>` gives each thread its own copy of a variable: per-thread `SimpleDateFormat`, the current transaction (Spring's `TransactionSynchronizationManager`), the security context, the logging MDC.

```java
private static final ThreadLocal<MessageDigest> SHA256 =
        ThreadLocal.withInitial(() -> MessageDigest.getInstance("SHA-256"));   // wrap the checked exception in real code

try {
    RequestContextHolder.set(ctx);
    handle();
} finally {
    RequestContextHolder.remove();       // pooled threads live forever: always clean up
}
```

`InheritableThreadLocal` copies the parent's value into a child thread *at creation*. With pools, "creation" happened long ago, so the value is whatever the first task left behind.

**Architect's view.**
- Thread-locals are implicit parameters. They make code hard to follow and break when work crosses a thread boundary (`CompletableFuture`, `@Async`, reactive). Propagate context explicitly or with a decorator (topic 81).
- With millions of virtual threads, per-thread caches of expensive objects are wasteful: the cache is never reused. Prefer **ScopedValue** (topic 89) for context, and a real pool for expensive objects.

**Pitfalls.** Forgetting `remove()` in a pool leaks data between requests (user A's tenant ID served to user B) and leaks memory, including whole classloaders in app servers.

---

## 10. Race conditions, critical sections and what "thread-safe" means

A class is **thread-safe** if it behaves correctly when used from several threads, with no extra synchronization by the caller.

The two shapes of race condition:

```java
// Read-modify-write: count++ is load, add, store. Two threads can both load 5 and both store 6.
count++;

// Check-then-act: the check is stale by the time you act on it.
if (!map.containsKey(k)) {     // both threads see "absent"
    map.put(k, create());      // both create
}
```

A **critical section** is code that must not run concurrently with itself on the same data. Ways to be safe, from best to worst:

1. **Don't share**: thread confinement (local variables, one owner thread, actors).
2. **Don't mutate**: immutable objects (topic 15).
3. **Use a thread-safe building block**: `ConcurrentHashMap.merge`, `AtomicLong`, `BlockingQueue`.
4. **Lock**: `synchronized` or `java.util.concurrent.locks`.

**Architect's view.** Thread safety is a property of a *class with its invariants*, not of individual fields. Two `AtomicInteger`s that must stay in step (lower ≤ upper) are not safe together, even though each one is. Document the policy: `@ThreadSafe`, `@Immutable`, `@NotThreadSafe`, and `@GuardedBy("lock")` on fields (topic 102).

**Pitfall.** "It passed the tests" means nothing for races. They depend on timing, core count, JIT state and load. Design for safety and test with forced contention (Level 9).
