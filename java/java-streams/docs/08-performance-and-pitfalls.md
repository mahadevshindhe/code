# 8. Performance and Pitfalls

[← Functional Patterns](07-functional-patterns-and-exceptions.md) · [Index](README.md) · [Next: Spring Boot →](09-streams-in-spring-boot.md)

## 8.1 Cost model

| Cost | Where it comes from | Mitigation |
|------|---------------------|------------|
| Pipeline setup | A few object allocations per stage + lambda capture | Irrelevant for N > ~100; matters only in very hot tiny loops |
| Megamorphic call sites | `Sink.accept` sees many lambda types across the app, so JIT can't always inline | Measure; for the hottest loop a `for` loop may win |
| Boxing | `Stream<Integer>`, `map(i -> i * 2)` on boxed values | `mapToInt`, `IntStream`, `sum()` |
| Stateful ops | `sorted`, `distinct` buffer everything | Filter first, sort last; DB `ORDER BY` |
| Ordered parallel | `limit`, `skip`, `findFirst`, `forEachOrdered` | `unordered()`, `findAny` |
| Collecting large results | Resizing `ArrayList`/`HashMap` | `toList()` on sized streams pre-sizes; `toCollection(() -> new ArrayList<>(n))` |

Modern JITs (C2, Graal) inline simple pipelines well. For most business code a stream is within noise of a loop. **Measure before rewriting.**

## 8.2 Measure with JMH, not `System.nanoTime`

```java
@BenchmarkMode(Mode.AverageTime) @OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Benchmark) @Fork(2) @Warmup(iterations = 5) @Measurement(iterations = 5)
public class SumBench {
    @Param({"1000", "1000000"}) int size;
    int[] data;

    @Setup public void setup() { data = ThreadLocalRandom.current().ints(size).toArray(); }

    @Benchmark public long loop()     { long s = 0; for (int v : data) s += v; return s; }
    @Benchmark public long stream()   { return Arrays.stream(data).asLongStream().sum(); }
    @Benchmark public long boxed()    { return Arrays.stream(data).boxed().mapToLong(Integer::longValue).sum(); }
    @Benchmark public long parallel() { return Arrays.stream(data).parallel().asLongStream().sum(); }
}
```

Typical shape of results: `loop ≈ stream` < `boxed`; `parallel` loses at 1 000 and wins at 1 000 000 on a multi-core box.

## 8.3 Order operations sensibly

```java
// Slow: sorts everything, then throws most away
orders.stream().sorted(byTotal).filter(paid).map(Order::id).toList();

// Fast: filter first (smaller sort), map last
orders.stream().filter(paid).sorted(byTotal).map(Order::id).toList();
```

## 8.4 Anti-pattern catalog

| # | Anti-pattern | Why it's bad | Fix |
|---|--------------|--------------|-----|
| 1 | `forEach(list::add)` into an outer list | Hidden side effect, broken in parallel | `toList()` / `collect` |
| 2 | `stream().count() > 0` | Traverses everything | `anyMatch(...)` / `!isEmpty()` |
| 3 | `filter(p).findFirst().isPresent()` | Verbose | `anyMatch(p)` |
| 4 | `collect(toList()).stream()` in the middle | Extra allocation, breaks laziness | Keep chaining, or use a Gatherer |
| 5 | `list.stream().forEach(...)` | Pointless stream | `list.forEach(...)` |
| 6 | `map.entrySet().stream().filter(e -> e.getKey().equals(k))` | O(n) lookup | `map.get(k)` |
| 7 | `Optional.get()` without check | NPE in disguise | `orElseThrow()`, `orElse`, `map` |
| 8 | `Stream<Integer>` arithmetic | Boxing | Primitive streams |
| 9 | `sorted().findFirst()` | O(n log n) | `min(cmp)` — O(n) |
| 10 | `reduce` to build collections | Copies or mutates identity | `collect` |
| 11 | Business logic in `peek` | May be skipped | `map` or a Gatherer |
| 12 | `parallelStream()` in a request handler | Competes for the shared common pool | Sequential, or dedicated executor |
| 13 | Blocking I/O in a parallel stream | Starves common pool | `mapConcurrent` / virtual threads |
| 14 | Not closing `Files.lines` / DB streams | File handle or connection leak | try-with-resources |
| 15 | Returning a lazy JPA `Stream` from a `@Transactional` method | Transaction ends before consumption | Consume inside the transaction (chapter 9) |
| 16 | `Collectors.toMap` without merge on non-unique keys | `IllegalStateException` in production | Merge function |
| 17 | Long, clever one-liners | Unreadable, hard to debug | Extract named methods / predicates |
| 18 | Mutating elements in `map` (`o -> { o.setX(..); return o; }`) | Hidden mutation, surprises with JPA dirty checking | Return new objects (records) or loop explicitly |
| 19 | `stream()` over Hibernate lazy collections inside a loop | N+1 queries | Fetch join / entity graph |
| 20 | `IntStream.range(0, list.size()).forEach(i -> list.get(i)...)` on `LinkedList` | O(n²) | Iterate directly |

## 8.5 Debugging streams

- IntelliJ IDEA **Stream Trace** (debugger: "Trace Current Stream Chain") shows each stage's input/output.
- `peek(x -> log.debug(...))` between stages; remove afterwards.
- Extract lambdas into named methods (`.filter(this::isEligible)`) so stack traces and breakpoints are meaningful.
- Stack traces from streams are deep (`ReferencePipeline$3$1.accept ...`). Read from the bottom-most frame in **your** package.

## 8.6 Memory

- `toList()` on a huge DB stream defeats streaming. Consume incrementally (`forEach`, `windowFixed` batches).
- `sorted()`/`distinct()` keep all elements in memory regardless of source laziness.
- `groupingBy` keeps every element; use downstream aggregation (`counting`, `summingX`) to keep only aggregates.
- Large `flatMap` fan-outs (`n × m`) can explode allocation; check sizes.
