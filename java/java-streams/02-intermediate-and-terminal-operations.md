# 2. Intermediate and Terminal Operations

[← Fundamentals](01-stream-fundamentals.md) · [Index](README.md) · [Next: Collectors →](03-collectors.md)

Domain used in the examples:

```java
record Customer(String id, String name, String country, Tier tier) {}
enum Tier { BRONZE, SILVER, GOLD }
record OrderLine(String sku, int qty, BigDecimal unitPrice) {
    BigDecimal amount() { return unitPrice.multiply(BigDecimal.valueOf(qty)); }
}
record Order(String id, Customer customer, List<OrderLine> lines, Status status, Instant createdAt) {
    BigDecimal total() { return lines.stream().map(OrderLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add); }
}
enum Status { NEW, PAID, SHIPPED, CANCELLED }
```

## 2.1 Intermediate operations at a glance

| Op | Stateful | Short-circuit | Notes |
|----|----------|---------------|-------|
| `filter(p)` | — | — | |
| `map(f)`, `mapToInt/Long/Double/Obj` | — | — | Keeps `SIZED` |
| `flatMap(f)` | — | — | Function returns a `Stream`; it is closed after use |
| `mapMulti(biConsumer)` *(16)* | — | — | Push 0..n elements without allocating a stream |
| `distinct()` | ✅ | — | Uses `equals`/`hashCode`, keeps the first occurrence when ordered |
| `sorted()`, `sorted(cmp)` | ✅ (barrier) | — | Stable for ordered streams |
| `peek(c)` | — | — | Debugging only; may be skipped (see 1.5) |
| `limit(n)`, `skip(n)` | ✅ (cheap sequential, expensive ordered-parallel) | `limit` ✅ | |
| `takeWhile(p)`, `dropWhile(p)` *(9)* | ✅ | `takeWhile` ✅ | Meaningful only on ordered streams |
| `boxed()`, `asLongStream()`, ... | — | — | Primitive ⇄ object |
| `parallel()`, `sequential()`, `unordered()`, `onClose()` | — | — | Mode switches. The **last** `parallel/sequential` call wins for the whole pipeline |
| `gather(g)` *(24)* | depends | depends | See [chapter 4](04-gatherers.md) |

## 2.2 `map`, `flatMap`, `mapMulti`

```java
// one-to-one
List<String> names = customers.stream().map(Customer::name).toList();

// one-to-many: all order lines across orders
List<OrderLine> allLines = orders.stream()
        .flatMap(o -> o.lines().stream())
        .toList();

// flatMap with Optional: drop empties
List<Customer> found = ids.stream()
        .map(customerRepo::findById)      // Stream<Optional<Customer>>
        .flatMap(Optional::stream)         // Stream<Customer>
        .toList();
```

### `mapMulti` *(16)*: imperative push, no intermediate streams

Good when each element produces a **small or conditional** number of outputs, or when you need to filter **and** cast in one step.

```java
// Expand each line into qty units, skipping zero-qty lines, without creating a Stream per element
Stream<String> units = lines.stream().<String>mapMulti((line, downstream) -> {
    for (int i = 0; i < line.qty(); i++) downstream.accept(line.sku());
});

// filter + cast in one step (type witness is required)
List<Integer> ints = Stream.<Object>of(1, "a", 2, 3.0)
        .<Integer>mapMulti((o, sink) -> { if (o instanceof Integer i) sink.accept(i); })
        .toList();

// Recursively flatten a tree
sealed interface Node permits Leaf, Branch {}
record Leaf(String value) implements Node {}
record Branch(List<Node> children) implements Node {}

static void expand(Node n, Consumer<String> sink) {
    switch (n) {
        case Leaf l   -> sink.accept(l.value());
        case Branch b -> b.children().forEach(c -> expand(c, sink));
    }
}
List<String> leaves = Stream.of(root).<String>mapMulti(Main::expand).toList();
```

| Use | When |
|-----|------|
| `flatMap` | The element already *has* a stream/collection (`order.lines().stream()`) |
| `mapMulti` | You compute 0..few outputs per element, or recursion, or filter+cast |

## 2.3 `filter` patterns

```java
// Predicate composition
Predicate<Order> paid = o -> o.status() == Status.PAID;
Predicate<Order> large = o -> o.total().compareTo(new BigDecimal("1000")) > 0;
Predicate<Order> gold = o -> o.customer().tier() == Tier.GOLD;

orders.stream().filter(paid.and(large.or(gold))).toList();
orders.stream().filter(Predicate.not(paid)).toList();          // Predicate.not (11)
strings.stream().filter(Predicate.not(String::isBlank)).toList();

// Type filtering with pattern matching
List<Leaf> leafs = nodes.stream()
        .filter(Leaf.class::isInstance)
        .map(Leaf.class::cast)
        .toList();
```

## 2.4 `distinct`, `sorted`, comparator chains

```java
// Multi-key sort, nulls last, reversed tier
List<Customer> sorted = customers.stream()
        .sorted(Comparator.comparing(Customer::tier).reversed()
                .thenComparing(Customer::country, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Customer::name, String.CASE_INSENSITIVE_ORDER))
        .toList();

// Top-N without sorting everything: O(n log k) with a bounded heap is better for huge n,
// but for moderate sizes sorted().limit() is clear and the JDK is fine.
List<Order> top5 = orders.stream()
        .sorted(Comparator.comparing(Order::total).reversed())
        .limit(5)
        .toList();

// distinct by key (no built-in): use a Gatherer (chapter 4) or toMap/groupingBy
Collection<Customer> oneVisitorPerCountry = customers.stream()
        .collect(Collectors.toMap(Customer::country, c -> c, (a, b) -> a, LinkedHashMap::new))
        .values();
```

> `distinct()` on an ordered parallel stream is expensive (it must keep the first occurrence). Add `unordered()` if order does not matter.

## 2.5 `takeWhile` / `dropWhile` *(9)*

Work on **ordered** data where a condition flips once:

```java
// Log lines are time-ordered: skip until the incident window, stop after it
List<LogLine> window = logLines.stream()
        .dropWhile(l -> l.ts().isBefore(from))
        .takeWhile(l -> l.ts().isBefore(to))
        .toList();
```

Unlike `filter`, `takeWhile` stops reading the source at the first failure, so it works on infinite or very large streams.

## 2.6 `limit`, `skip`, and pagination in memory

```java
static <T> List<T> page(List<T> all, int page, int size) {
    return all.stream().skip((long) page * size).limit(size).toList();
}
```

For lists, `all.subList(from, to)` is O(1) and clearer. Paginate in the **database**, not in a stream (see chapters 9–10).

## 2.7 `peek`: debugging only

```java
orders.stream()
      .filter(paid)
      .peek(o -> log.debug("paid: {}", o.id()))
      .map(Order::total)
      .reduce(BigDecimal.ZERO, BigDecimal::add);
```

`peek` may not run at all if the pipeline can skip it (`count()` on a `SIZED` stream). Never put business logic in it.

## 2.8 Terminal operations at a glance

| Op | Returns | Notes |
|----|---------|-------|
| `forEach`, `forEachOrdered` | `void` | `forEach` ignores order in parallel |
| `toArray()`, `toArray(String[]::new)` | array | |
| `toList()` *(16)* | unmodifiable `List`, nulls allowed | Prefer for read-only results |
| `collect(Collector)` | anything | [chapter 3](03-collectors.md) |
| `collect(supplier, accumulator, combiner)` | mutable container | Low-level, e.g. `StringBuilder` |
| `reduce(identity, op)` | `T` | |
| `reduce(op)` | `Optional<T>` | |
| `reduce(identity, accumulator, combiner)` | `U` | Map+reduce in one step, combiner used in parallel |
| `count`, `min(cmp)`, `max(cmp)` | `long` / `Optional` | |
| `findFirst`, `findAny` | `Optional` | `findAny` is cheaper in parallel |
| `anyMatch`, `allMatch`, `noneMatch` | `boolean` | Short-circuit |
| `iterator()`, `spliterator()` | | Escape hatch; lazy, pulls on demand |

## 2.9 `reduce` done right

```java
// Sum of BigDecimals: identity + associative op
BigDecimal revenue = orders.stream().map(Order::total).reduce(BigDecimal.ZERO, BigDecimal::add);

// Three-arg form: fold Orders straight into a total (accumulator) and merge partial totals (combiner)
BigDecimal revenue2 = orders.stream().reduce(
        BigDecimal.ZERO,
        (acc, o) -> acc.add(o.total()),
        BigDecimal::add);

// Max by key
Optional<Order> biggest = orders.stream().max(Comparator.comparing(Order::total));
```

Rules:

- `identity` must satisfy `op(identity, x) == x`. `reduce(1, Integer::sum)` is a bug that shows up only in parallel.
- `op` must be **associative**. Subtraction and averaging are not; use a collector (`averagingDouble`, `summarizingInt`).
- Do not use `reduce` to build collections (`reduce(new ArrayList<>(), ...)`): it either mutates the identity or copies on every step. Use `collect`.

## 2.10 Primitive streams

```java
int totalQty = orders.stream()
        .flatMap(o -> o.lines().stream())
        .mapToInt(OrderLine::qty)
        .sum();

IntSummaryStatistics stats = lines.stream().mapToInt(OrderLine::qty).summaryStatistics();
// stats.getMin(), getMax(), getAverage(), getSum(), getCount()

OptionalDouble avg = IntStream.of(scores).average();

// Index-based access when you really need the index
IntStream.range(0, list.size())
        .filter(i -> i % 2 == 0)
        .mapToObj(list::get)
        .toList();

// char streams
long vowels = text.chars().filter(c -> "aeiou".indexOf(c) >= 0).count();
String upper = text.codePoints()             // handles surrogate pairs, unlike chars()
        .map(Character::toUpperCase)
        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
        .toString();
```

There are only `IntStream`, `LongStream` and `DoubleStream`. `byte`/`short`/`char`/`float` widen to these.

## 2.11 `Optional` as a 0..1 stream

```java
String city = customerRepo.findById(id)
        .map(Customer::address)
        .map(Address::city)
        .filter(Predicate.not(String::isBlank))
        .orElse("UNKNOWN");

// or() (9): lazy fallback chain
Optional<Config> cfg = fromEnv().or(this::fromFile).or(this::defaults);

// ifPresentOrElse (9)
cfg.ifPresentOrElse(this::apply, () -> log.warn("no config"));
```

Guidelines: return `Optional` from methods that may have no result; don't use it for fields, parameters or collections (return an empty collection instead).
