# Level 4 – Atomics and Non-Blocking Algorithms

Topics 33–40. Goal: understand compare-and-set, the atomic classes built on it, and when lock-free is (and isn't) worth it.

---

## 33. Compare-and-set (CAS)

CAS is one CPU instruction (`LOCK CMPXCHG` on x86, `LDXR/STXR` or LSE `CAS` on ARM): *"if the value at address X is still `expected`, set it to `new`; tell me whether it worked"*. Every lock-free algorithm is a loop around it:

```java
long current, next;
do {
    current = value.get();          // 1. read
    next = current + 1;             // 2. compute (no side effects!)
} while (!value.compareAndSet(current, next));   // 3. publish, or retry if someone beat us
```

Nobody blocks: a thread that loses the race just retries. Under low/moderate contention this beats locking (no parking, no context switch). Under **heavy** contention on one variable, retries waste CPU and a lock or a striped structure (`LongAdder`) wins. Lab 04 `CasCounter` counts its own retries so you can watch contention happen.

**Pitfall.** The compute step can run several times, so it must be a pure function: no I/O, no logging, no incrementing other counters (this applies to `updateAndGet`, `accumulateAndGet`, `ConcurrentHashMap.compute` as well).

---

## 34. The atomic classes

| Class | Typical use |
|---|---|
| `AtomicBoolean` | once-only flags (`compareAndSet(false, true)` → "I'm the one who initializes") |
| `AtomicInteger` / `AtomicLong` | sequence numbers, counters that must be exact at every read |
| `AtomicReference<V>` | swap an immutable state object (Lab 02 `ConfigHolder`, Lab 09 `TokenBucket`) |
| `AtomicIntegerArray` / `AtomicLongArray` / `AtomicReferenceArray` | per-slot atomic arrays |

Useful methods (JDK 8+): `getAndUpdate`, `updateAndGet`, `getAndAccumulate`, `accumulateAndGet`. JDK 9 added memory-mode variants: `getPlain`, `getAcquire`, `setRelease`, `compareAndExchange`, `weakCompareAndSetVolatile`.

**Architect's view.** An `AtomicReference` to an immutable record lets you update *several fields together* atomically without a lock: build a new record, CAS it in. This is the main lock-free design tool in application code.

---

## 35. LongAdder and LongAccumulator

`LongAdder` keeps a base value plus a dynamically grown array of padded cells. Under contention each thread hashes to its own cell, so writers rarely collide. `sum()` adds them all up.

```java
LongAdder hits = new LongAdder();
hits.increment();            // scales with cores
long total = hits.sum();     // NOT an atomic snapshot while writers are active

LongAccumulator max = new LongAccumulator(Math::max, Long.MIN_VALUE);
max.accumulate(latency);
```

| | `AtomicLong` | `LongAdder` |
|---|---|---|
| Write under contention | CAS retries, one hot cache line | near-linear scaling |
| Read | exact, cheap | sums cells, not a snapshot |
| `incrementAndGet` (read-your-write) | yes | no |
| Memory | 1 field | grows to ~#cores cells |

Use `LongAdder` for **metrics and statistics** (Lab 04 `RequestStats`); use `AtomicLong` when you need the value as part of the logic (IDs, sequence numbers, limits). Micrometer counters use adders internally.

---

## 36. The ABA problem

CAS checks that the value is *equal*, not that it is *unchanged*: if it went A → B → A meanwhile, CAS succeeds. That matters when the value's identity carries meaning, classically in lock-free structures that reuse nodes (a popped node is freed and pushed again; the stale `next` pointer is then corrupt).

Fixes:
- **`AtomicStampedReference`**: pairs the reference with an `int` version; bump it on every write (Lab 04 `VersionedBox`).
- **`AtomicMarkableReference`**: a reference plus a boolean (used for "logically deleted" marks in lock-free lists).
- **Don't reuse nodes**: allocate fresh immutable nodes. Garbage collection then guarantees a reference can't be recycled while someone still holds it. That's why ABA is rare in Java and common in C++.

The same idea appears one level up as **optimistic locking with a version column** in databases (`UPDATE ... WHERE id=? AND version=?`).

---

## 37. Field updaters and VarHandle CAS

When you have millions of small objects, an `AtomicLong` per object costs an extra object (16+ bytes header + pointer). Put a `volatile` field directly in your class and CAS it through a shared handle:

```java
// Legacy (JDK 5): reflection-based updaters
private static final AtomicLongFieldUpdater<Node> HITS =
        AtomicLongFieldUpdater.newUpdater(Node.class, "hits");
private volatile long hits;
HITS.incrementAndGet(this);

// Modern (JDK 9): VarHandle, faster and supports all memory modes
private static final VarHandle HITS_VH = MethodHandles.lookup().findVarHandle(Node.class, "hits", long.class);
HITS_VH.getAndAdd(this, 1L);
```

This is how `ConcurrentHashMap`, `CompletableFuture`, `FutureTask` and `AbstractQueuedSynchronizer` work internally.

---

## 38. Lock-free data structures

**Treiber stack** (Lab 04 `TreiberStack`): `head` is an `AtomicReference`; push and pop each CAS the head. Simple and correct with immutable nodes.

**Michael–Scott queue**: lock-free FIFO with separate head and tail; a thread that finds the tail lagging *helps* advance it before doing its own work. `ConcurrentLinkedQueue` is an optimized version.

Other JDK lock-free structures: `ConcurrentLinkedDeque`, `ConcurrentSkipListMap` (lock-free skip list), `LinkedTransferQueue`. Outside the JDK: JCTools (specialized SPSC/MPSC queues, used by Netty and many reactive libraries) and the LMAX Disruptor (topic 109).

**Architect's view.** Don't write your own lock-free structure for production. Correct ones need deep knowledge of the memory model, `jcstress` tests and peer review. Knowing how they work helps you choose and debug the library ones.

---

## 39. Progress guarantees

| Class | Guarantee | Example |
|---|---|---|
| Blocking | a stalled thread (pre-empted, GC'd, page fault) holding a lock stops everyone | `synchronized`, `ReentrantLock` |
| Obstruction-free | a thread running alone finishes in finite steps | some STM designs |
| Lock-free | *some* thread always makes progress; individual threads may starve | CAS loops, Treiber stack, `ConcurrentLinkedQueue` |
| Wait-free | *every* thread finishes in a bounded number of steps | `AtomicLong.getAndAdd` on x86 (`LOCK XADD`), some SPSC queues |

Lock-free matters for latency tails: a thread descheduled while holding a lock delays all others; a thread descheduled mid-CAS delays nobody.

---

## 40. Spin-waiting and Thread.onSpinWait

Spinning (busy-waiting on a flag) avoids the microseconds of park/unpark when the wait is expected to be *very* short, at the cost of burning a core.

```java
while (!ready) {
    Thread.onSpinWait();    // JDK 9: emits PAUSE on x86 (and the equivalent on ARM): saves power, frees the sibling hyper-thread
}
```

**Rules.** Spin only when the wait is shorter than a context switch, there are more cores than spinning threads, and you have measured. Otherwise use a blocking primitive. Never spin on a virtual thread: it occupies a carrier thread and starves other virtual threads. JDK locks already spin briefly before parking, so you rarely need to do it yourself.
