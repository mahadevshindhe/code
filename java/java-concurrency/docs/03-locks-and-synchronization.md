# Level 3 – Locks and Synchronization

Topics 21–32. Goal: use each lock type for the job it fits, and design lock usage so deadlock is impossible rather than unlikely.

---

## 21. Intrinsic locks (monitors) and reentrancy

Every Java object has a monitor. `synchronized` acquires it:

```java
public synchronized void add(int x) { total += x; }            // locks `this`
public static synchronized void reset() { ... }                 // locks the Class object
public void add2(int x) { synchronized (lock) { total += x; } } // explicit lock object
```

- **Reentrant**: a thread holding the monitor can enter it again (otherwise a synchronized method calling another would self-deadlock).
- **Released automatically** on exit, exceptions included.
- **Not interruptible, no timeout**. A thread waiting to enter is `BLOCKED` until it gets in.

**Prefer a private final lock object** over `this` or the class: any outside code can `synchronized (yourObject)` and interfere with your locking (a *denial of service by accident*).

**Pitfalls.** Synchronizing on a `String` literal, a boxed `Integer`, or a value-based class (shared instances, and value classes in future JDKs will reject it). Synchronizing on a field that gets reassigned (`synchronized (list)` then `list = new ArrayList<>()`): threads end up locking different objects.

---

## 22. wait / notify / notifyAll: guarded blocks

Monitors double as condition queues:

```java
synchronized (lock) {
    while (!conditionHolds()) {     // ALWAYS a loop: spurious wake-ups and stolen conditions
        lock.wait();                // releases the monitor while waiting
    }
    act();
}

synchronized (lock) {
    changeState();
    lock.notifyAll();               // wake all waiters; each re-checks its condition
}
```

- `wait`/`notify` must be called while holding that object's monitor (else `IllegalMonitorStateException`).
- `notify()` wakes one arbitrary waiter. It is only safe when all waiters wait for the same condition and any one of them can make progress. Default to `notifyAll()`.

**Architect's view.** This is the low-level layer. In new code use `BlockingQueue`, `CountDownLatch`, `Semaphore` or `Condition` (topic 24) instead. You'll still meet `wait/notify` in legacy code reviews.

---

## 23. Lock and ReentrantLock

`java.util.concurrent.locks.Lock` does everything `synchronized` does plus:

| Feature | `synchronized` | `ReentrantLock` |
|---|---|---|
| Try without blocking | ✗ | `tryLock()` |
| Timeout | ✗ | `tryLock(time, unit)` |
| Interruptible wait | ✗ | `lockInterruptibly()` |
| Fairness | ✗ | `new ReentrantLock(true)` |
| Several condition queues | one per object | `newCondition()` any number |
| Non-block-structured | ✗ | lock in one method, unlock in another (careful) |
| Diagnostics | thread dump | plus `isLocked`, `getQueueLength`, `hasQueuedThreads` |
| Auto-release | yes | **no**: you must `unlock()` in `finally` |

```java
lock.lock();                 // outside the try: if lock() throws, we don't unlock what we never got
try {
    mutate();
} finally {
    lock.unlock();
}
```

**Fairness** grants the lock in arrival order. It prevents starvation but cuts throughput a lot (no barging: every hand-off is a context switch). Use it only when starvation is observed.

**Choosing.** On modern JDKs, `synchronized` and `ReentrantLock` perform similarly under typical contention. Since JDK 24 (JEP 491), `synchronized` no longer pins virtual threads either (topic 86). Pick `synchronized` for simple, short critical sections; pick `ReentrantLock` when you need timeouts, interruptibility, `tryLock` or several conditions.

---

## 24. Condition

A `Condition` is a `wait`/`notify` queue tied to a `Lock`, and you can have several per lock. Lab 03 `BoundedBuffer` uses `notFull` and `notEmpty`, so producers wake only consumers and vice versa (with one monitor you'd need `notifyAll` and wake everyone).

```java
lock.lock();
try {
    while (count == capacity) notFull.await();   // releases lock while waiting
    enqueue(x);
    notEmpty.signal();
} finally {
    lock.unlock();
}
```

`await(time, unit)` / `awaitNanos` give bounded waits. `signal` vs `signalAll` has the same trade-off as `notify` vs `notifyAll`.

---

## 25. ReadWriteLock

`ReentrantReadWriteLock` lets many readers in at once, or one writer exclusively.

```java
private final ReadWriteLock rw = new ReentrantReadWriteLock();
V get(K k) { rw.readLock().lock();  try { return map.get(k); }   finally { rw.readLock().unlock(); } }
void put(K k, V v) { rw.writeLock().lock(); try { map.put(k, v); } finally { rw.writeLock().unlock(); } }
```

- Downgrading (hold write, acquire read, release write) is allowed. Upgrading (read → write) is not: it deadlocks if two readers try.
- It only pays off when reads are long and much more frequent than writes. For short reads, the bookkeeping of the read lock (a CAS on shared state per acquire) can make it *slower* than a plain lock.
- Writers can starve under a constant stream of readers in non-fair mode.

**Architect's view.** For read-mostly data, *copy-on-write with an immutable snapshot* (`AtomicReference<ImmutableState>`, `CopyOnWriteArrayList`) usually beats a RW lock: reads take no lock at all.

---

## 26. StampedLock

`StampedLock` (JDK 8) adds **optimistic reads**: read without locking, then validate that no writer intervened.

```java
long stamp = sl.tryOptimisticRead();
double cx = x, cy = y;                 // may be inconsistent: only use local copies
if (!sl.validate(stamp)) {             // a writer slipped in: fall back to a real read lock
    stamp = sl.readLock();
    try { cx = x; cy = y; } finally { sl.unlockRead(stamp); }
}
return Math.hypot(cx, cy);
```

Lab 03 `Point` checks that readers never see a torn (x, y) pair.

**Pitfalls.** It is **not reentrant**, has no `Condition`s, and is easy to misuse: code between `tryOptimisticRead` and `validate` must tolerate garbage values (no loops over a possibly-inconsistent size, no throwing). Use it for small, hot, value-type state, not as a general lock.

---

## 27. Deadlock

Four conditions (Coffman) must all hold: mutual exclusion, hold-and-wait, no pre-emption, **circular wait**. Break any one.

```java
// Thread 1: transfer(a, b)  locks a, then b
// Thread 2: transfer(b, a)  locks b, then a      → each waits for the other forever
```

Prevention strategies (Lab 03 `TransferService`):

1. **Global lock ordering**: always lock the lower ID first. Breaks circular wait. The standard fix.
2. **tryLock with timeout and back-off**: give up and retry. Breaks hold-and-wait, risks livelock unless back-off is randomized.
3. **One coarser lock**: fewer locks, less concurrency, no cycles.
4. **Don't call alien methods while holding a lock**: callbacks, listeners and overridable methods can take locks you don't know about. Copy state under the lock, call out after releasing it ("open calls").

Detection: `jstack`/`jcmd <pid> Thread.print` reports "Found one Java-level deadlock", and `ThreadMXBean.findDeadlockedThreads()` (Lab 03 `DeadlockDetector`) finds both monitor and `ReentrantLock` cycles. A JVM never recovers from a deadlock on monitors; threads blocked in `lockInterruptibly()` can at least be interrupted out of it (the Lab 03 test does exactly that).

**Resource deadlocks** count too: a pool of size N whose tasks wait on other tasks in the same pool (topic 104); two services each holding a DB connection and waiting for the other's row lock.

---

## 28. Livelock and starvation

- **Livelock**: threads keep reacting to each other and make no progress (two `tryLock` loops that back off and retry in lock-step). Fix with randomized back-off.
- **Starvation**: a thread never gets the resource: unfair locks under heavy contention, readers starving writers, low-priority work behind a saturated queue. Fix with fairness, separate pools/queues per priority, bounded waits.

---

## 29. Reducing contention

Lock contention turns parallel code serial (Amdahl, topic 1). Options, in order of preference:

1. **Shrink the critical section**: compute outside, lock only the shared update. No I/O under a lock, ever.
2. **Lock splitting**: independent state, independent locks.
3. **Lock striping**: N locks for N partitions of the data (`hash(key) % N`). Old `ConcurrentHashMap` used 16 segments; Guava has `Striped<Lock>`.
4. **Non-blocking structures**: atomics, `LongAdder`, `ConcurrentHashMap` (Level 4–5).
5. **Immutability + copy-on-write**: readers never lock.
6. **Confinement / sharding by key**: route all work for key K to one thread (single-writer principle, topic 109).

---

## 30. How HotSpot implements locks

- **Fast path**: an uncontended `synchronized` is a CAS on the object header (lightweight locking). JDK 23 made the new lightweight-locking implementation the default; it keeps lock records on a per-thread lock stack instead of stack-displaced headers.
- **Inflation**: on contention or `wait()`, the lock is inflated to an `ObjectMonitor` with an entry queue. Threads spin adaptively for a while before parking.
- **Biased locking** was deprecated and disabled in JDK 15 (JEP 374) and removed later; any tuning advice mentioning `-XX:+UseBiasedLocking` is obsolete.
- **JIT optimizations**: *lock elision* (escape analysis proves the object never escapes the thread, so the lock disappears) and *lock coarsening* (adjacent sync blocks on the same object are merged).
- j.u.c locks are built on **AbstractQueuedSynchronizer** (topic 31), not on monitors.

---

## 31. LockSupport and AbstractQueuedSynchronizer (AQS)

`LockSupport.park()` / `unpark(thread)` are the primitive under every j.u.c blocking class. A permit model: `unpark` before `park` makes the next `park` return immediately, so there is no lost-wakeup race.

**AQS** holds an `int state` plus a FIFO queue of parked threads. Subclasses only define what `state` means:

| Class | state means |
|---|---|
| `ReentrantLock` | hold count (0 = free) |
| `Semaphore` | available permits |
| `CountDownLatch` | remaining count |
| `ReentrantReadWriteLock` | high 16 bits readers, low 16 bits write holds |

Write your own synchronizer by extending AQS (`tryAcquire`/`tryRelease`, or the shared variants) when no standard one fits. That is rare.

---

## 32. Choosing a synchronization mechanism

| Need | Use |
|---|---|
| Publish immutable state, swap versions | `volatile` / `AtomicReference` |
| Single counter or flag | `AtomicLong` / `AtomicBoolean`; `LongAdder` if hot and write-mostly |
| Map with compound per-key updates | `ConcurrentHashMap.compute/merge` |
| Short critical section over several fields | `synchronized` |
| Need timeout, `tryLock`, interruptible wait, several conditions | `ReentrantLock` |
| Long read-mostly sections | `ReentrantReadWriteLock`, or copy-on-write |
| Tiny hot value-type state | `StampedLock` optimistic read |
| Hand work between threads | `BlockingQueue` |
| Limit concurrent access | `Semaphore` |
| Wait for N events | `CountDownLatch`, `Phaser` |
| Coordination across JVM instances | **none of the above**: database row locks / optimistic versions, or a distributed lock with fencing tokens (topic 113) |
