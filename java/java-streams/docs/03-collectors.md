# 3. Collectors

[← Operations](02-intermediate-and-terminal-operations.md) · [Index](README.md) · [Next: Gatherers →](04-gatherers.md)

A `Collector<T, A, R>` is a **mutable reduction** recipe made of four functions plus flags:

```
supplier()       () -> A               create a container
accumulator()    (A, T) -> void        fold one element in
combiner()       (A, A) -> A           merge two partial containers (parallel)
finisher()       A -> R                convert the container to the result
characteristics  IDENTITY_FINISH, UNORDERED, CONCURRENT
```

Examples use the domain from [chapter 2](02-intermediate-and-terminal-operations.md). `import static java.util.stream.Collectors.*;` is assumed.

## 3.1 To collections

| Collector | Result | Notes |
|-----------|--------|-------|
| `toList()` | `ArrayList` today, but unspecified | Use `Stream.toList()` *(16)* for read-only |
| `toUnmodifiableList()` *(10)* | unmodifiable | **Rejects nulls** (NPE) — differs from `Stream.toList()` |
| `toSet()`, `toUnmodifiableSet()` | | |
| `toCollection(TreeSet::new)` | any `Collection` | Pick the implementation |
| `toMap(k, v)` | `HashMap` | Throws on duplicate key and on null value |
| `toMap(k, v, merge)` | `HashMap` | |
| `toMap(k, v, merge, LinkedHashMap::new)` | chosen map | Keep insertion order, or `TreeMap::new` |
| `toUnmodifiableMap(...)` *(10)* | unmodifiable | |
| `toConcurrentMap(...)` | `ConcurrentHashMap` | Parallel-friendly |

### `toMap` traps

```java
// 1. Duplicate keys → IllegalStateException: Duplicate key ...
Map<String, Customer> byCountry = customers.stream().collect(toMap(Customer::country, c -> c));

// Fix: say what a duplicate means
Map<String, Customer> firstPerCountry = customers.stream()
        .collect(toMap(Customer::country, c -> c, (first, second) -> first));

// 2. Null values → NullPointerException from HashMap.merge, even with no duplicates
Map<String, String> emails = users.stream().collect(toMap(User::id, User::email)); // email may be null

// Fix: filter, use Optional, or collect manually
Map<String, String> emails2 = users.stream()
        .collect(HashMap::new, (m, u) -> m.put(u.id(), u.email()), HashMap::putAll);

// 3. Index by id (the most common use)
Map<String, Order> byId = orders.stream().collect(toMap(Order::id, Function.identity()));
```

## 3.2 Joining and strings

```java
String csv = customers.stream().map(Customer::name).collect(joining(", ", "[", "]"));
```

## 3.3 Aggregation collectors

```java
long n                     = orders.stream().collect(counting());
Optional<Order> max        = orders.stream().collect(maxBy(Comparator.comparing(Order::total)));
int qty                    = lines.stream().collect(summingInt(OrderLine::qty));
double avgQty              = lines.stream().collect(averagingInt(OrderLine::qty));
IntSummaryStatistics stats = lines.stream().collect(summarizingInt(OrderLine::qty));
BigDecimal sum             = orders.stream().collect(reducing(BigDecimal.ZERO, Order::total, BigDecimal::add));
```

On their own these are clumsier than `count()`, `max()`, `mapToInt().sum()`. They exist to be used as **downstream collectors** inside `groupingBy`/`partitioningBy`.

## 3.4 `groupingBy`: the workhorse

```java
// Map<Status, List<Order>>
Map<Status, List<Order>> byStatus = orders.stream().collect(groupingBy(Order::status));

// Enum keys: EnumMap is faster and ordered
Map<Status, Long> countByStatus = orders.stream()
        .collect(groupingBy(Order::status, () -> new EnumMap<>(Status.class), counting()));

// Revenue per country, sorted by country
Map<String, BigDecimal> revenueByCountry = orders.stream()
        .collect(groupingBy(o -> o.customer().country(), TreeMap::new,
                 reducing(BigDecimal.ZERO, Order::total, BigDecimal::add)));

// Multi-level: country → tier → order ids
Map<String, Map<Tier, List<String>>> nested = orders.stream()
        .collect(groupingBy(o -> o.customer().country(),
                 groupingBy(o -> o.customer().tier(),
                            mapping(Order::id, toList()))));

// Composite key with a record (equals/hashCode for free)
record CountryTier(String country, Tier tier) {}
Map<CountryTier, Long> counts = orders.stream()
        .collect(groupingBy(o -> new CountryTier(o.customer().country(), o.customer().tier()), counting()));
```

### Downstream adapters

| Adapter | Use |
|---------|-----|
| `mapping(f, down)` | Transform before collecting (`mapping(Order::id, toSet())`) |
| `filtering(p, down)` *(9)* | Filter **inside** each group. Unlike `filter()` before `groupingBy`, keeps empty groups |
| `flatMapping(f, down)` *(9)* | One-to-many inside a group (`flatMapping(o -> o.lines().stream(), ...)`) |
| `collectingAndThen(down, finisher)` | Post-process each group's result (`Collections::unmodifiableList`, `Optional::get`) |
| `reducing(...)`, `counting()`, `summingX`, `averagingX`, `maxBy`, `minBy`, `joining` | Aggregate each group |
| `teeing(d1, d2, merger)` *(12)* | Two aggregates in one pass |

```java
// Every status present as key, even if it has zero big orders
Map<Status, List<Order>> bigByStatus = orders.stream()
        .collect(groupingBy(Order::status,
                 filtering(o -> o.total().compareTo(new BigDecimal("1000")) > 0, toList())));

// Distinct SKUs ordered per customer
Map<String, Set<String>> skusPerCustomer = orders.stream()
        .collect(groupingBy(o -> o.customer().id(),
                 flatMapping(o -> o.lines().stream().map(OrderLine::sku), toCollection(TreeSet::new))));

// Biggest order per customer, no Optional in the map
Map<String, Order> biggestPerCustomer = orders.stream()
        .collect(groupingBy(o -> o.customer().id(),
                 collectingAndThen(maxBy(Comparator.comparing(Order::total)), Optional::orElseThrow)));
// Equivalent and often clearer:
Map<String, Order> biggest2 = orders.stream()
        .collect(toMap(o -> o.customer().id(), Function.identity(),
                 BinaryOperator.maxBy(Comparator.comparing(Order::total))));
```

## 3.5 `partitioningBy`

Always returns a map with **both** `true` and `false` keys.

```java
Map<Boolean, List<Order>> paidOrNot = orders.stream()
        .collect(partitioningBy(o -> o.status() == Status.PAID));

Map<Boolean, Long> validCount = requests.stream()
        .collect(partitioningBy(validator::isValid, counting()));
```

## 3.6 `teeing` *(12)*: two results in one pass

```java
record Range(BigDecimal min, BigDecimal max) {}
Range range = orders.stream().map(Order::total).collect(teeing(
        minBy(Comparator.naturalOrder()),
        maxBy(Comparator.naturalOrder()),
        (min, max) -> new Range(min.orElse(null), max.orElse(null))));

// Average as BigDecimal (there is no averagingBigDecimal)
BigDecimal avg = orders.stream().map(Order::total).collect(teeing(
        reducing(BigDecimal.ZERO, BigDecimal::add),
        counting(),
        (sum, count) -> count == 0 ? BigDecimal.ZERO
                                   : sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_EVEN)));
```

## 3.7 Concurrent collectors

```java
ConcurrentMap<Status, List<Order>> m = orders.parallelStream()
        .unordered()
        .collect(groupingByConcurrent(Order::status));
```

`groupingByConcurrent`/`toConcurrentMap` have the `CONCURRENT` + `UNORDERED` characteristics: all threads accumulate into **one** `ConcurrentHashMap` instead of building per-thread maps and merging them. Faster for large parallel inputs; the order of values inside each list is not defined.

## 3.8 Writing a custom collector

### With `Collector.of`

```java
// Collect into Guava-style ImmutableList without Guava, or any builder-based type
static <T> Collector<T, ?, List<T>> toImmutableListOrdered() {
    return Collector.of(
            ArrayList<T>::new,
            List::add,
            (left, right) -> { left.addAll(right); return left; },
            Collections::unmodifiableList);
}

// Top-N by comparator with a bounded min-heap: O(n log k), works in parallel
static <T> Collector<T, ?, List<T>> topN(int n, Comparator<? super T> cmp) {
    return Collector.of(
            () -> new PriorityQueue<T>(cmp),
            (pq, t) -> { pq.offer(t); if (pq.size() > n) pq.poll(); },
            (a, b) -> { b.forEach(t -> { a.offer(t); if (a.size() > n) a.poll(); }); return a; },
            pq -> pq.stream().sorted(cmp.reversed()).toList());
}

List<Order> top3 = orders.stream().collect(topN(3, Comparator.comparing(Order::total)));
```

### Implementing the interface (when you need named state)

```java
/** Builds a Money statistics object in one pass. */
final class MoneyStats {
    BigDecimal sum = BigDecimal.ZERO, min, max;
    long count;

    void accept(BigDecimal v) {
        sum = sum.add(v);
        min = (min == null || v.compareTo(min) < 0) ? v : min;
        max = (max == null || v.compareTo(max) > 0) ? v : max;
        count++;
    }
    MoneyStats combine(MoneyStats o) {
        if (o.count == 0) return this;
        if (count == 0) return o;
        sum = sum.add(o.sum);
        min = min.min(o.min);
        max = max.max(o.max);
        count += o.count;
        return this;
    }
    static Collector<BigDecimal, MoneyStats, MoneyStats> collector() {
        return Collector.of(MoneyStats::new, MoneyStats::accept, MoneyStats::combine,
                            Collector.Characteristics.IDENTITY_FINISH);
    }
}

MoneyStats s = orders.stream().map(Order::total).collect(MoneyStats.collector());
```

### Correctness contract (test it)

- **Identity**: `combiner(a, supplier())` must equal `a`.
- **Associativity**: splitting the input anywhere and combining must give the same result as sequential.
- Declare `UNORDERED` only if the result does not depend on encounter order; `CONCURRENT` only if the accumulator is thread-safe on a **single shared** container.
- `IDENTITY_FINISH` lets the framework skip the finisher: only valid when `A` is assignable to `R`.

A quick test: run the collector on the same data with `.stream()` and `.parallelStream()` and compare.

## 3.9 Choosing the right collector

| Need | Use |
|------|-----|
| Read-only list | `stream.toList()` |
| Map id → object | `toMap(Obj::id, identity())` |
| Map with duplicates | `toMap(k, v, merge)` or `groupingBy` |
| Counts per key | `groupingBy(k, counting())` |
| Sum per key (BigDecimal) | `groupingBy(k, reducing(ZERO, f, BigDecimal::add))` or `toMap(k, f, BigDecimal::add)` |
| Two aggregates in one pass | `teeing` |
| Top-N | Custom bounded-heap collector, or `sorted().limit(n)` for small inputs |
| Order-preserving map | `toMap(..., LinkedHashMap::new)` |
| Enum key | `groupingBy(k, () -> new EnumMap<>(E.class), down)` |
