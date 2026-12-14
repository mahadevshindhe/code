# Level 2 – The Java Memory Model

Topics 11–20. Goal: know exactly when a write in one thread is guaranteed visible to a read in another, and why "it works on my laptop" proves nothing.

---

## 11. Why a memory model exists

Without synchronization, three layers are allowed to reorder or hide your writes:

1. **The compiler / JIT** reorders independent statements, hoists reads out of loops, keeps values in registers.
2. **The CPU** executes out of order and buffers stores (store buffers) before they reach cache.
3. **The cache hierarchy** gives each core its own view for a while.

```java
// Thread A                 // Thread B
data = 42;                  while (!ready) { }      // may spin forever: JIT hoists the read
ready = true;               print(data);            // may print 0: stores reordered
```

The **Java Memory Model** (JLS chapter 17, JSR-133) is a contract: if your program has no **data races** (topic 20), it behaves as if every action happened in one global order (sequential consistency). If it has races, you get far weaker guarantees. x86 is fairly strong (only store→load reordering), ARM (AWS Graviton, Apple Silicon) is much weaker, so racy code that "works" on x86 can break when you move to ARM.

---

## 12. Happens-before

*Happens-before* (HB) is the rule for visibility: if action A happens-before B, then B sees A's effects. The edges you get:

| Edge | A happens-before B when... |
|---|---|
| Program order | A comes before B in the same thread |
| Monitor lock | an unlock of monitor M comes before every later lock of M |
| Volatile | a write to volatile v comes before every later read of v that sees it |
| Thread start | `t.start()` comes before every action in `t` |
| Thread join | every action in `t` comes before `t.join()` returns (or `isAlive()` returns false) |
| Interrupt | `t.interrupt()` comes before `t` detects the interrupt |
| Final fields | constructor end (the "freeze") comes before any read through a correctly published reference |
| j.u.c | e.g. `queue.put(x)` before `take()` returns x; `future.complete(v)` before `get()` returns; `latch.countDown()` before `await()` returns; executor submit before the task runs |

HB is **transitive**: if A hb B and B hb C, then A hb C. This is how you "piggyback": plain writes before a volatile write are visible to a thread after it reads that volatile.

```java
// Writer                         // Reader
config = loadConfig();   // plain  if (ready) {               // volatile read sees true
ready = true;            // volatile   use(config);           // guaranteed to see the loaded config
                                   }
```

**Architect's view.** Every j.u.c class documents its *memory consistency effects* in its javadoc. When you pass an object through a `BlockingQueue`, `CompletableFuture` or `ExecutorService`, you get safe hand-off for free. Hand-rolled signalling via plain fields gets nothing.

---

## 13. volatile

A `volatile` field gives:
- **Visibility**: reads always see the latest write (in the synchronization order).
- **Ordering**: no reordering of earlier writes past a volatile write, or of later reads before a volatile read (release/acquire), plus total order among all volatile accesses.
- **Atomic reads/writes of `long`/`double`** (plain ones may tear into two 32-bit halves, topic 20).

It does **not** give atomicity of compound actions: `volatileCount++` is still a race.

Use it for: stop flags (Lab 02 `StopFlag`), status fields written by one thread and read by many, publishing an immutable object reference, the DCL field (topic 17).

**Pitfall.** `volatile` on a reference makes the *reference* visible, not later mutations inside the object it points to. `volatile List<X> list` followed by `list.add(x)` from several threads is broken.

---

## 14. synchronized and memory

Entering a `synchronized` block is an *acquire* (you see everything written before the last release of that monitor); leaving it is a *release*. Locks therefore give mutual exclusion **and** visibility. All `java.util.concurrent.locks.Lock` implementations give the same memory semantics.

**Pitfall.** Synchronizing writes but not reads. The reader has no HB edge, so it may see stale or partially constructed state. Both sides must use the *same* lock.

---

## 15. final fields and immutability

The JMM gives `final` fields a special guarantee: **initialization safety**. Any thread that obtains a reference to an object, *however* it got it (even through a data race), sees the correctly constructed values of its final fields and of everything reachable through them as of the end of the constructor. Provided `this` did not escape during construction.

An immutable class:
- all fields `final` (and `private`);
- no setters;
- defensive copies of mutable inputs and outputs (`List.copyOf`, `Map.copyOf`);
- `this` never escapes the constructor (don't register listeners or start threads in it);
- class is `final` (or constructors are private), so a subclass can't add mutable state.

Records are shallowly immutable (final fields), but a record holding a `List` is only as immutable as that list: copy it in the compact constructor.

**Architect's view.** Immutable objects are thread-safe with zero coordination and are the cheapest concurrency tool you have. The pattern "immutable state + one `AtomicReference` to swap versions" (Lab 02 `ConfigHolder`) handles config reloads, routing tables and feature flags without a single lock.

**Pitfall.** Starting a thread or registering `this` as a listener in a constructor lets other threads see a half-built object, final fields included.

---

## 16. Safe publication

*Publishing* an object means making it reachable by another thread. It is **safe** when both the reference and the object's state are visible. The safe idioms:

1. Initialize from a **static initializer** (`static final Foo FOO = new Foo();`), protected by the class-init lock.
2. Store the reference in a **volatile** field or an `AtomicReference`.
3. Store it in a **final** field of a correctly constructed object.
4. Store it in a field **guarded by a lock**, read under the same lock.
5. Put it in a **thread-safe collection** or hand it over through a queue, future or executor.

Effectively immutable objects (not mutated after publication) only need safe publication. Mutable objects need safe publication *and* a lock (or confinement) for every later access.

---

## 17. Double-checked locking and lazy initialization

The broken classic:

```java
private static Helper helper;                 // not volatile: BROKEN
static Helper get() {
    if (helper == null) {
        synchronized (X.class) {
            if (helper == null) helper = new Helper();   // reference can be published before the constructor's writes
        }
    }
    return helper;                                // another thread may see a half-built Helper
}
```

Correct options (Lab 02 `LazySingletons`):

```java
// 1. Initialization-on-demand holder: lazy, lock-free after init, guaranteed by class loading.
private static final class Holder { static final Helper INSTANCE = new Helper(); }
static Helper get() { return Holder.INSTANCE; }

// 2. DCL with volatile (needed for instance fields, where a holder class doesn't fit).
private volatile Helper helper;
Helper get() {
    Helper h = helper;                     // single volatile read on the fast path
    if (h == null) {
        synchronized (this) {
            h = helper;
            if (h == null) helper = h = new Helper();
        }
    }
    return h;
}

// 3. An enum singleton, or simply eager init. Usually the lazy part isn't needed at all.
```

JDK 25 adds a preview **Stable Values** API (`StableValue`, JEP 502), later revised as **Lazy Constants** (JEP 526 in JDK 26), for "set at most once, then treated as constant by the JIT". Watch it, don't depend on it until it's final.

**Architect's view.** In a DI container (Spring), singletons are created once at startup and safely published by the container. You rarely need DCL in application code.

---

## 18. VarHandle access modes and fences

`java.lang.invoke.VarHandle` (JDK 9) replaced `sun.misc.Unsafe` for field-level atomic operations. It has graded memory modes, weakest to strongest:

| Mode | Methods | Guarantees | Use |
|---|---|---|---|
| Plain | `get`/`set` | none beyond normal fields | single-thread code |
| Opaque | `getOpaque`/`setOpaque` | no word tearing, eventually visible, per-variable order | progress flags, stats |
| Release/Acquire | `setRelease`/`getAcquire` | one-way ordering, like the two halves of a lock | producer/consumer hand-off, single-writer queues |
| Volatile | `getVolatile`/`setVolatile` | full volatile semantics | default |

Plus atomic ops: `compareAndSet`, `compareAndExchange`, `weakCompareAndSet*`, `getAndAdd`, `getAndBitwiseOr`... and fences `VarHandle.fullFence()`, `acquireFence()`, `releaseFence()`.

```java
private static final VarHandle VALUE = MethodHandles.lookup()
        .findVarHandle(Counter.class, "value", long.class);   // in a static init block, catch ReflectiveOperationException
private volatile long value;

VALUE.compareAndSet(this, expected, next);
```

`AtomicLong.lazySet` is `setRelease`. Lab 04 `CasCounter` builds a counter on a raw VarHandle CAS.

**Architect's view.** Weaker modes are for library authors writing queues and ring buffers (Disruptor, JCTools, Netty), and they need jcstress tests (topic 97). In application code, use volatile and the `Atomic*` classes.

---

## 19. False sharing and @Contended

CPUs move memory in **cache lines** (64 bytes on x86 and most ARM; 128 on Apple M-series). If two threads write two *different* variables that sit on the same line, the line bounces between cores (cache-coherence traffic) and both slow down dramatically, though there is no logical sharing.

```java
class Counters {          // a and b are probably on one cache line
    volatile long a;      // written by thread 1
    volatile long b;      // written by thread 2: false sharing
}
```

Fixes: pad fields apart, use separate objects, or the JDK-internal `@jdk.internal.vm.annotation.Contended` (needs `--add-exports java.base/jdk.internal.vm.annotation=ALL-UNNAMED` and `-XX:-RestrictContended` for user code). `LongAdder`, `ConcurrentHashMap`'s counter cells, `Thread`'s random seeds and `ForkJoinPool` already use it.

**Architect's view.** Only care after a profiler (JFR, perf `c2c`) points at it, typically in per-core counters, ring buffer sequences and arrays of per-thread slots.

---

## 20. Data races, race conditions, tearing

- A **data race** (JMM term): two accesses to the same variable from different threads, at least one a write, not ordered by happens-before. Racy programs lose sequential consistency.
- A **race condition**: a correctness bug due to timing. You can have one without a data race (check-then-act where each step is individually synchronized) and a data race without a bug (benign races like `String.hashCode` caching, which tolerate recomputation).
- **Word tearing**: plain `long` and `double` writes may be split into two 32-bit writes (JLS 17.7). 64-bit HotSpot doesn't tear in practice, but the spec allows it. `volatile` forbids it.
- **Out-of-thin-air** values are forbidden even for racy programs: you can see a stale value, never one nobody wrote (except for the `long`/`double` tearing case).

**Architect's view.** Code review rule: every mutable field read by more than one thread needs a stated policy: final, volatile, atomic, guarded by a named lock, or confined. If nobody can say which, it's a bug.
