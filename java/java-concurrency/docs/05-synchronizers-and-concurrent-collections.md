# Level 5 – Synchronizers and Concurrent Collections

Topics 41–55. Goal: pick the right ready-made coordination tool or collection, and know where their guarantees stop.

---

## 41. CountDownLatch

A one-shot gate: `await()` blocks until `countDown()` has been called N times. It can't be reset.

```java
CountDownLatch ready = new CountDownLatch(services.size());
services.forEach(s -> pool.submit(() -> { s.warmUp(); ready.countDown(); }));
if (!ready.await(30, TimeUnit.SECONDS)) throw new IllegalStateException("warm-up timed out");
```

Two classic uses (Lab 05 `StartingGate.latchRace`): a **start gate** (count 1; all workers `await`, the coordinator counts down once so they start together), and a **completion gate** (count N; each worker counts down, the coordinator awaits).

**Pitfall.** Put `countDown()` in `finally`. A worker that throws before counting down leaves the waiter hanging (always use a timed `await` in production code).

---

## 42. CyclicBarrier

N threads wait for each other at a barrier point, then all proceed. It **resets** automatically for the next round, and an optional *barrier action* runs once per trip (by the last thread to arrive). Lab 05 `StartingGate.barrierRounds`.

If one party is interrupted or times out, the barrier **breaks** and all waiters get `BrokenBarrierException`: failure is all-or-nothing, which is what you want for lock-step algorithms (iterative simulations, parallel matrix solvers).

---

## 43. Phaser

A reusable barrier whose party count can change: parties `register()` and `arriveAndDeregister()` between phases. It also supports tiering (a tree of phasers for thousands of parties) and `onAdvance` to terminate after a number of phases. Lab 05 `StartingGate.phaserWithLeavers` has workers leaving at different phases.

| | CountDownLatch | CyclicBarrier | Phaser |
|---|---|---|---|
| Reusable | no | yes | yes |
| Parties change at runtime | no | no | yes |
| Waiters ≠ arrivers | yes | no | yes (`arrive` without waiting) |
| Failure propagation | none | breaks for all | none |

---

## 44. Semaphore

A counter of permits. `acquire()` takes one (waits if none), `release()` returns one.

```java
Semaphore dbPermits = new Semaphore(10);
if (!dbPermits.tryAcquire(200, TimeUnit.MILLISECONDS)) throw new RejectedException();
try { return query(); } finally { dbPermits.release(); }
```

Uses: **bulkheads** (limit concurrent calls to a dependency, Lab 05 `ConcurrencyLimiter`), bounding concurrency with virtual threads (Lab 08), resource pools. A semaphore with one permit is a non-reentrant mutex that *any* thread can release.

**Pitfalls.**
- Releasing permits you never acquired silently *raises* the limit. Release only in the `finally` of a successful acquire.
- A semaphore limits *active* work, not *waiting* work: 10,000 threads queued on `acquire()` is still an unbounded queue. Use `tryAcquire` with a timeout to shed load.
- It's per JVM: 5 instances × 10 permits = 50 concurrent DB calls.

---

## 45. Exchanger

Two threads swap objects at a rendezvous point. The classic use is double buffering: the producer fills buffer A while the consumer drains B, then they swap. Rare in service code; know it exists.

---

## 46. Synchronized wrappers vs concurrent collections

| | `Collections.synchronizedMap(m)` / `Vector` / `Hashtable` | `ConcurrentHashMap` etc. |
|---|---|---|
| Locking | one lock for the whole collection | fine-grained / lock-free |
| Iteration | **you** must hold the lock for the whole loop, or get `ConcurrentModificationException` | weakly consistent, never throws CME |
| Compound actions | need external locking | atomic methods (`putIfAbsent`, `compute`, `merge`) |
| Scalability | serial | scales with cores |

```java
Map<K, V> m = Collections.synchronizedMap(new HashMap<>());
synchronized (m) {                     // required for iteration
    for (var e : m.entrySet()) ...
}
```

**Never** share a plain `HashMap` between writer threads. Before Java 8 a concurrent resize could create a cycle and spin a CPU at 100% forever; today it "only" loses entries and corrupts state.

---

## 47. ConcurrentHashMap

**How it works (JDK 8+).** An array of bins. Inserting into an empty bin is a CAS; changing a non-empty bin locks only that bin's first node (`synchronized`). Bins with more than 8 entries become red-black trees. Resizing is cooperative: threads that touch the map during a resize help move bins. Reads never lock. `size()` uses `LongAdder`-style counter cells and is an estimate under concurrent change; `mappingCount()` returns a `long`.

**Atomic per-key operations** are the main reason to use it:

```java
counts.merge(word, 1L, Long::sum);                         // atomic increment
cache.computeIfAbsent(key, k -> load(k));                  // atomic create-once
map.compute(key, (k, v) -> v == null ? init() : v.next()); // atomic read-modify-write
map.putIfAbsent(k, v);  map.replace(k, oldV, newV);  map.remove(k, v);
```

Lab 05 `WordCounter.addRacy` (get-then-put) lost about 37% of the counts with 8 threads in one run; `merge` loses none.

**Bulk parallel operations**: `forEach`, `search`, `reduce` with a `parallelismThreshold`, running in the common pool.

**Pitfalls.**
- The function in `compute*`/`merge` runs **while holding the bin lock**. Keep it short; never do I/O or call back into the same map (recursive `computeIfAbsent` on the same map can throw `IllegalStateException("Recursive update")` or deadlock). For slow loads, store a `CompletableFuture` and load outside the lock (Lab 09 `SingleFlightCache`).
- Null keys and values are not allowed (a `null` from `get` must mean "absent").
- Several calls are not atomic together: `if (!map.containsKey(k)) map.put(k, v)` is still a race.
- `ConcurrentHashMap` is not a cache: no size bound, no expiry. Use Caffeine.

---

## 48. CopyOnWriteArrayList / CopyOnWriteArraySet

Every write copies the whole backing array; reads and iterations work on an immutable snapshot with no locking. Ideal when reads vastly outnumber writes and the list is small: listener lists, routing rules, plugin registries. Terrible for write-heavy or large lists (O(n) copy per write).

Iterators never throw CME, but they don't see writes made after they were created, and `iterator.remove()` is unsupported.

---

## 49. The BlockingQueue family

| Queue | Bounded | Ordering | Notes |
|---|---|---|---|
| `ArrayBlockingQueue` | yes (fixed) | FIFO | one lock for put and take; predictable memory; optional fairness |
| `LinkedBlockingQueue` | optional (default `Integer.MAX_VALUE`!) | FIFO | separate put/take locks: higher throughput; node per element |
| `LinkedBlockingDeque` | optional | both ends | work-stealing designs |
| `PriorityBlockingQueue` | **no** | by priority | unbounded; `put` never blocks |
| `DelayQueue` | no | by delay expiry | elements implement `Delayed`; retry/timeout scheduling |
| `SynchronousQueue` | capacity 0 | hand-off | `put` waits for a `take`; used by `newCachedThreadPool` |
| `LinkedTransferQueue` | no | FIFO | `transfer()` waits until consumed; very efficient hand-off |

Methods come in four flavours: throw (`add`/`remove`), special value (`offer`/`poll`), block (`put`/`take`), time out (`offer(e, t, u)`/`poll(t, u)`). `drainTo` moves many elements in one lock acquisition, which is good for batching.

**Architect's view.** A **bounded** queue is back-pressure: when consumers fall behind, producers slow down or get rejected, instead of memory silently filling up. Every unbounded queue in a server is a latent `OutOfMemoryError` and a latency explosion: by Little's law, a queue of 1 million items at 1,000/s means 1,000 s of waiting.

---

## 50. ConcurrentLinkedQueue and ConcurrentLinkedDeque

Unbounded, lock-free, non-blocking (no `take`, only `poll` that returns `null`). Good for MPMC hand-off where consumers are already busy and you don't want them to park. `size()` is O(n) and only an estimate: don't call it in a hot path.

---

## 51. ConcurrentSkipListMap / ConcurrentSkipListSet

Lock-free **sorted** map/set (O(log n)), the concurrent counterpart of `TreeMap`. Supports `headMap`, `tailMap`, `ceilingKey`, `pollFirstEntry` concurrently. Uses: order books, time-ordered event indexes, leaderboards, rate-limit windows keyed by timestamp.

---

## 52. Producer–consumer and shutdown

The standard decoupling pattern (Lab 05 `Pipeline`):

```
producer(s) ──put──► [ bounded BlockingQueue ] ──take──► consumer(s)
```

Stopping consumers cleanly:
- **Poison pill**: enqueue one sentinel per consumer after the last real item. Consumers exit when they take it. Order-preserving: everything before the pill is processed.
- **Interruption**: `shutdownNow()` or `thread.interrupt()`; `take()` throws `InterruptedException`. Fast, but in-flight items are dropped.
- **Closed flag + timed poll**: `poll(100, ms)` in a loop checking a volatile `closed` flag.

**Pitfall.** With an *unbounded* queue, a producer that outpaces consumers hides the problem until OOM. With *several producers*, use a counter (or a latch) to know when the last one finished before sending pills.

---

## 53. Immutable collections and copy-on-write state

`List.of`, `Set.of`, `Map.of`, `List.copyOf`, `Collectors.toUnmodifiableList()`, `stream.toList()` produce **truly immutable** collections: safe to share freely once safely published. By contrast, `Collections.unmodifiableList(list)` is only a read-only *view*: if someone still holds `list`, they can change it underneath you.

The pattern: keep state as an immutable collection in a `volatile` field or `AtomicReference`; writers build a modified copy and swap (CAS) it in; readers just read the field. Lock-free reads, O(n) writes: right for config, routing and permission tables.

---

## 54. Iteration semantics

- **Fail-fast** (`ArrayList`, `HashMap`): throws `ConcurrentModificationException` on a best-effort basis when the collection changed during iteration. A debugging aid, not a guarantee; CME is often thrown in *single-threaded* code that removes inside a for-each.
- **Weakly consistent** (`ConcurrentHashMap`, `ConcurrentLinkedQueue`, `ConcurrentSkipListMap`): never throws; reflects the state at some point at or after the iterator's creation; may or may not show later changes; each element at most once.
- **Snapshot** (`CopyOnWriteArrayList`): exactly the state when the iterator was created.

Aggregate methods (`size`, `isEmpty`, `containsValue`) on concurrent collections are approximate under concurrent writes. Don't base decisions on them.

---

## 55. Choosing a concurrent collection

| Need | Choose |
|---|---|
| Key–value, concurrent read/write | `ConcurrentHashMap` |
| Sorted key–value, range queries | `ConcurrentSkipListMap` |
| Cache with bound/expiry | Caffeine (not a JDK class) |
| Read-mostly small list (listeners) | `CopyOnWriteArrayList` |
| Concurrent set | `ConcurrentHashMap.newKeySet()` |
| Hand-off with back-pressure | `ArrayBlockingQueue` (or bounded `LinkedBlockingQueue`) |
| Delayed / scheduled items | `DelayQueue` |
| Non-blocking MPMC queue | `ConcurrentLinkedQueue` |
| Direct hand-off, no buffering | `SynchronousQueue` / `LinkedTransferQueue` |
| Share unchanging data | `List.of` / `Map.copyOf` |
