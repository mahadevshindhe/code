# 4. Gatherers (Java 24+)

[← Collectors](03-collectors.md) · [Index](README.md) · [Next: Parallel Streams →](05-parallel-streams.md)

`Stream.gather(Gatherer)` (JEP 485, final in **Java 24**) is the missing **custom intermediate operation**. Before it, anything that was not `map`/`filter`/`flatMap` (windows, running totals, dedupe by key, "stop after X") required collecting to a list and starting over, or external mutable state.

> `Collector` is to terminal operations what `Gatherer` is to intermediate operations.

## 4.1 Anatomy

```
Gatherer<T, A, R>
  initializer()   () -> A                                       per-stream private state
  integrator()    (A state, T element, Downstream<R> d) -> boolean   push 0..n results; return false to stop
  combiner()      (A, A) -> A                                   only for parallel gatherers
  finisher()      (A state, Downstream<R> d) -> void            flush remaining state at end
```

- `T` input type, `A` state type (`Void` if stateless), `R` output type.
- The integrator returns `false` to **short-circuit** (like `limit`).
- `downstream.push(r)` returns `false` when downstream doesn't want more; respect it.
- `downstream.isRejecting()` lets you check before doing expensive work.
- Gatherers compose: `g1.andThen(g2)`, and `stream.gather(a).gather(b)` is fused.

## 4.2 Built-in gatherers (`java.util.stream.Gatherers`)

| Gatherer | Does | Example output for `1..7` |
|----------|------|---------------------------|
| `windowFixed(3)` | Non-overlapping windows, last one may be short | `[1,2,3] [4,5,6] [7]` |
| `windowSliding(3)` | Overlapping windows | `[1,2,3] [2,3,4] ... [5,6,7]` |
| `fold(() -> 0, Integer::sum)` | Ordered fold, emits **one** result | `28` |
| `scan(() -> 0, Integer::sum)` | Running fold, emits every step | `1 3 6 10 15 21 28` |
| `mapConcurrent(n, f)` | Applies `f` on **virtual threads**, max `n` at a time, **keeps order** | |

```java
// Batch inserts: chunk of 500 ids per call
ids.stream()
   .gather(Gatherers.windowFixed(500))
   .forEach(batch -> repository.deleteAllByIdInBatch(batch));

// Moving average over 7 days of daily revenue
List<BigDecimal> movingAvg = dailyRevenue.stream()
        .gather(Gatherers.windowSliding(7))
        .map(w -> w.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                   .divide(BigDecimal.valueOf(w.size()), 2, RoundingMode.HALF_EVEN))
        .toList();

// Running balance of a ledger
List<BigDecimal> balances = transactions.stream()
        .map(Tx::amount)
        .gather(Gatherers.scan(() -> BigDecimal.ZERO, BigDecimal::add))
        .toList();

// Call a slow remote service for each id, 16 in flight, results in input order
List<Price> prices = skus.stream()
        .gather(Gatherers.mapConcurrent(16, pricingClient::fetch))
        .toList();
```

### `mapConcurrent` notes for architects

- Uses one **virtual thread per element**, bounded by `maxConcurrency`. Great for blocking I/O (HTTP, JDBC); pointless for CPU work.
- Preserves encounter order, so a slow element delays later ones from being emitted (but not from being *processed*).
- If a task throws, the exception propagates and remaining in-flight tasks are cancelled (interrupted).
- It is a clean replacement for `CompletableFuture.supplyAsync` fan-out code with a hand-rolled semaphore.
- Still apply **back-pressure upstream**: respect rate limits of the remote service, bulkheads, timeouts inside `f`.

## 4.3 Writing custom gatherers

### Stateless: a `map`+`filter` in one (just to see the shape)

```java
static <T, R> Gatherer<T, ?, R> mapNotNull(Function<? super T, ? extends R> f) {
    return Gatherer.of((Void unused, T element, Gatherer.Downstream<? super R> down) -> {
        R r = f.apply(element);
        return r == null || down.push(r);
    });
}
```

### Distinct by key

```java
static <T, K> Gatherer<T, ?, T> distinctBy(Function<? super T, ? extends K> key) {
    return Gatherer.ofSequential(
            HashSet<K>::new,
            Gatherer.Integrator.ofGreedy((seen, element, down) ->
                    !seen.add(key.apply(element)) || down.push(element)));
}

List<Customer> onePerCountry = customers.stream().gather(distinctBy(Customer::country)).toList();
```

`Integrator.ofGreedy` tells the runtime that this integrator never short-circuits on its own, which enables optimisations.

### Take until (inclusive) — something `takeWhile` cannot do

```java
static <T> Gatherer<T, ?, T> takeUntilInclusive(Predicate<? super T> stop) {
    return Gatherer.ofSequential((Void unused, T e, Gatherer.Downstream<? super T> down) ->
            down.push(e) && !stop.test(e));
}

// Read events up to and including the first FAILED one
events.stream().gather(takeUntilInclusive(e -> e.type() == FAILED)).toList();
```

### Group consecutive runs (with a finisher)

```java
/** Splits a stream into lists of consecutive elements that share a key: AAB BA → [AA][BB][A]. */
static <T, K> Gatherer<T, ?, List<T>> groupRuns(Function<? super T, ? extends K> key) {
    class State { K key; List<T> run = new ArrayList<>(); }
    return Gatherer.ofSequential(
            State::new,
            Gatherer.Integrator.ofGreedy((s, e, down) -> {
                K k = key.apply(e);
                if (!s.run.isEmpty() && !Objects.equals(s.key, k)) {
                    boolean more = down.push(List.copyOf(s.run));
                    s.run.clear();
                    if (!more) return false;
                }
                s.key = k;
                s.run.add(e);
                return true;
            }),
            (s, down) -> { if (!s.run.isEmpty()) down.push(List.copyOf(s.run)); });
}

// Sessionise click events by user (input sorted by user, then time)
clicks.stream().gather(groupRuns(Click::userId)).map(Session::of).toList();
```

### Rate limiter / throttling (side effects belong in a gatherer, not `peek`)

```java
static <T> Gatherer<T, ?, T> throttle(int perSecond) {
    long gapNanos = 1_000_000_000L / perSecond;
    return Gatherer.ofSequential(
            () -> new long[]{System.nanoTime() - gapNanos},
            (last, e, down) -> {
                long wait = last[0] + gapNanos - System.nanoTime();
                if (wait > 0) LockSupport.parkNanos(wait);
                last[0] = System.nanoTime();
                return down.push(e);
            });
}
```

### Parallel-capable gatherer (needs a combiner)

```java
/** Like reduce, but as an intermediate op that emits one value; usable in parallel. */
static <T> Gatherer<T, ?, Long> countingGatherer() {
    return Gatherer.of(
            () -> new long[1],
            Gatherer.Integrator.ofGreedy((c, e, down) -> { c[0]++; return true; }),
            (a, b) -> { a[0] += b[0]; return a; },
            (c, down) -> down.push(c[0]));
}
```

Without a combiner (`ofSequential`) the gatherer stage runs sequentially even in a parallel stream; other stages can still run in parallel.

## 4.4 Gatherer vs Collector vs `mapMulti`

| Need | Tool |
|------|------|
| 0..n outputs per input, no state | `mapMulti` / `flatMap` |
| State across elements, output is a stream | `Gatherer` |
| Short-circuit on a custom condition | `Gatherer` (integrator returns `false`) |
| Final aggregate (map, list, number) | `Collector` |
| Collector logic but as an intermediate step | `Gatherers.fold` or a custom gatherer with a finisher |
