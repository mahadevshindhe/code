# 1. Stream Fundamentals

[Index](README.md) · [Next: Operations →](02-intermediate-and-terminal-operations.md)

## 1.1 What a stream is (and is not)

| Stream | Collection |
|--------|------------|
| Describes a computation | Stores data |
| Lazy: nothing runs until a terminal op | Eager: elements exist in memory |
| Single use | Can be iterated many times |
| Can be infinite | Always finite |
| Internal iteration (library drives the loop) | External iteration (you drive the loop) |
| Can run in parallel without code changes | Parallelism is your job |

Internal iteration is the key design decision. Because the library owns the loop it can **fuse** stages, **short-circuit**, **split** the work across threads and **skip** work it can prove is unnecessary.

## 1.2 Anatomy of a pipeline

```java
record Order(String id, String customer, BigDecimal total, Status status, Instant createdAt) {}
enum Status { NEW, PAID, SHIPPED, CANCELLED }

List<String> bigPaidCustomers = orders.stream()              // source
        .filter(o -> o.status() == Status.PAID)               // intermediate, stateless
        .filter(o -> o.total().compareTo(new BigDecimal("1000")) > 0)
        .map(Order::customer)                                 // intermediate, stateless
        .distinct()                                           // intermediate, STATEFUL
        .sorted()                                             // intermediate, STATEFUL
        .toList();                                            // terminal
```

Inside the JDK (`java.util.stream.ReferencePipeline`):

1. `stream()` creates a **head** stage that wraps the collection's `Spliterator`.
2. Every intermediate call returns a **new stage** linked to the previous one. Nothing is evaluated.
3. The terminal op builds a chain of `Sink` objects (one per stage), wrapped from last to first.
4. The source's `Spliterator.forEachRemaining` (or `tryAdvance` if short-circuiting) pushes each element into the first `Sink`.

### Vertical (per element) processing

```java
Stream.of("a", "b", "c")
      .peek(s -> System.out.println("filter " + s))
      .filter(s -> !s.equals("b"))
      .peek(s -> System.out.println("map    " + s))
      .map(String::toUpperCase)
      .forEach(s -> System.out.println("out    " + s));
```

```
filter a
map    a
out    A
filter b
filter c
map    c
out    C
```

Each element travels the whole chain before the next one starts. A **stateful** op such as `sorted()` breaks this: it collects everything upstream, sorts, then pushes downstream.

## 1.3 Laziness proved

```java
Stream<String> s = names.stream().filter(n -> {
    System.out.println("never printed");
    return true;
});
// no terminal op → nothing printed
```

```java
// Infinite source + short-circuit = finite work
int firstPrimeOver1M = IntStream.iterate(1_000_001, i -> i + 2)
        .filter(MathUtil::isPrime)
        .findFirst()
        .orElseThrow();
```

## 1.4 Stream sources

| Source | Example | Notes |
|--------|---------|-------|
| Collection | `list.stream()`, `set.parallelStream()` | Splitting quality depends on the collection (`ArrayList` great, `LinkedList` poor) |
| Array | `Arrays.stream(arr, from, to)`, `Stream.of(a, b)` | Primitive overloads return `IntStream` etc. |
| Map | `map.entrySet().stream()` | Use `Map.Entry.comparingByValue()` for sorting |
| Values | `Stream.of(x)`, `Stream.ofNullable(x)` *(9)*, `Stream.empty()` | `ofNullable` gives 0 or 1 element |
| Generators | `Stream.iterate(seed, hasNext, next)` *(9)*, `Stream.generate(supplier)` | `generate` is unordered and infinite: add `limit` |
| Ranges | `IntStream.range(0, n)`, `rangeClosed`, `LongStream.range` | Splits perfectly |
| Builder | `Stream.builder().add(a).add(b).build()` | Good when the count is unknown and you avoid a temp list |
| Concatenation | `Stream.concat(a, b)` | Deep nesting can cause `StackOverflowError`. Use `Stream.of(a, b, c).flatMap(identity())` |
| Text | `str.chars()`, `str.lines()` *(11)*, `pattern.splitAsStream(s)`, `matcher.results()` *(9)* | |
| I/O | `Files.lines(p)`, `Files.walk(dir)`, `reader.lines()` | **Must close** |
| Random | `random.ints(n, lo, hi)`, `RandomGenerator.of("L64X128MixRandom").doubles()` *(17)* | |
| Optional | `optional.stream()` *(9)* | 0 or 1 element, great inside `flatMap` |
| Custom | `StreamSupport.stream(spliterator, parallel)` | See [chapter 6](06-spliterators-and-custom-sources.md) |

## 1.5 Stream flags (Spliterator characteristics)

The pipeline tracks flags and uses them to skip work:

| Flag | Meaning | Optimisation it enables |
|------|---------|-------------------------|
| `SIZED` | Exact size known | `toArray()`/`toList()` allocate the exact array; `count()` may not traverse at all *(9+)* |
| `SUBSIZED` | Splits are also sized | Parallel collection into pre-sized arrays |
| `ORDERED` | Encounter order is defined | — (it costs you in parallel) |
| `DISTINCT` | No duplicates | `distinct()` becomes a no-op (e.g. on a `HashSet` stream) |
| `SORTED` | Already sorted by natural order | `sorted()` becomes a no-op (e.g. on a `TreeSet` stream) |
| `NONNULL`, `IMMUTABLE`, `CONCURRENT` | Source guarantees | Used by custom sources and concurrent collections |

```java
// count() does not run map() at all: size is known and map() keeps SIZED
long n = List.of(1, 2, 3).stream().map(i -> { System.out.println(i); return i; }).count();
// prints nothing on Java 9+. Never rely on side effects inside a stream.
```

`filter` and `flatMap` clear `SIZED`. `map` keeps it. `sorted` sets `SORTED`. `unordered()` clears `ORDERED`.

## 1.6 Encounter order

- `List`, arrays, `iterate`, `range` are **ordered**. `HashSet`, `HashMap` views and `generate` are **not**.
- Ordered streams keep order through `map`/`filter`/`sorted`/`toList`, even in parallel.
- `forEach` does **not** respect order in parallel. Use `forEachOrdered` when order matters.
- If you don't need order, call `.unordered()`: it makes `distinct`, `limit`, `skip` and `findAny` much cheaper in parallel.

## 1.7 Short-circuiting

| Op | Kind | Stops when |
|----|------|------------|
| `limit(n)` | intermediate | `n` elements have passed |
| `takeWhile(p)` *(9)* | intermediate | predicate first fails |
| `findFirst()`, `findAny()` | terminal | first element |
| `anyMatch`, `allMatch`, `noneMatch` | terminal | result is decided |
| A `Gatherer` whose integrator returns `false` *(24)* | intermediate | integrator says stop |

`allMatch` on an empty stream returns `true` (vacuous truth). `anyMatch` on an empty stream returns `false`.

## 1.8 Single use and `onClose`

```java
Stream<String> s = list.stream();
s.count();
s.count(); // IllegalStateException: stream has already been operated upon or closed
```

Re-use the **source**, or a `Supplier<Stream<T>>`:

```java
Supplier<Stream<Order>> paid = () -> orders.stream().filter(o -> o.status() == Status.PAID);
long count = paid.get().count();
BigDecimal sum = paid.get().map(Order::total).reduce(BigDecimal.ZERO, BigDecimal::add);
```

Streams are `AutoCloseable`. `close()` runs all registered `onClose` handlers. Collections don't need closing; **I/O, JDBC and JPA streams do**:

```java
try (Stream<String> lines = Files.lines(path)
        .onClose(() -> log.info("closed {}", path))) {
    return lines.filter(l -> l.startsWith("ERROR")).count();
}
```

## 1.9 Rules for the lambdas you pass

The `java.util.stream` package docs define the contract:

1. **Non-interfering**: don't modify the source during the pipeline (`ConcurrentModificationException` or worse, silent bugs).
2. **Stateless**: the result must not depend on state that changes during execution.
3. **Side-effect free**: allowed only for diagnostics (`peek` with logging) or terminal `forEach`.
4. For `reduce`/`collect`: the combining functions must be **associative**, the identity must be a true **identity**.

```java
// WRONG: shared mutable state, breaks in parallel and hides intent
List<String> out = new ArrayList<>();
orders.stream().map(Order::id).forEach(out::add);

// RIGHT
List<String> out = orders.stream().map(Order::id).toList();
```

## 1.10 Streams vs loops: when to choose which

Use a stream when the code is a **transformation** (filter → map → aggregate) and reads as a sentence.
Use a loop when you need:

- checked exceptions thrown from the body,
- `break`/`continue` across complex conditions or early `return` from the enclosing method,
- mutation of several local variables at once,
- index arithmetic over neighbours (or use a Gatherer *(24)*),
- the hottest inner loop of a latency-critical path (measure first).
