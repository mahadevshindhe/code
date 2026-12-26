# 7. Functional Patterns and Exceptions

[← Spliterators](06-spliterators-and-custom-sources.md) · [Index](README.md) · [Next: Performance →](08-performance-and-pitfalls.md)

## 7.1 Checked exceptions in lambdas

`Function`, `Predicate` etc. do not declare checked exceptions. Options, from simplest to most structured:

### a) Wrap at the call site

```java
List<String> contents = paths.stream()
        .map(p -> {
            try { return Files.readString(p); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        })
        .toList();
```

### b) A reusable adapter

```java
@FunctionalInterface
interface ThrowingFunction<T, R> {
    R apply(T t) throws Exception;

    static <T, R> Function<T, R> unchecked(ThrowingFunction<T, R> f) {
        return t -> {
            try { return f.apply(t); }
            catch (RuntimeException e) { throw e; }
            catch (IOException e) { throw new UncheckedIOException(e); }
            catch (Exception e) { throw new IllegalStateException(e); }
        };
    }
}

List<String> contents = paths.stream().map(unchecked(Files::readString)).toList();
```

### c) Errors as values: collect failures instead of aborting

Use this when one bad record must not kill a whole import.

```java
sealed interface Result<T> permits Ok, Err {
    static <T> Result<T> of(Callable<T> c) {
        try { return new Ok<>(c.call()); }
        catch (Exception e) { return new Err<>(e); }
    }
}
record Ok<T>(T value) implements Result<T> {}
record Err<T>(Exception error) implements Result<T> {}

Map<Boolean, List<Result<Customer>>> outcome = csvLines.stream()
        .map(line -> Result.of(() -> parser.parse(line)))
        .collect(Collectors.partitioningBy(r -> r instanceof Ok));

List<Customer> good = outcome.get(true).stream()
        .map(r -> ((Ok<Customer>) r).value())
        .toList();

// Or with pattern matching (21)
List<Customer> good2 = results.stream().<Customer>mapMulti((r, sink) -> {
    switch (r) {
        case Ok<Customer>(var v)  -> sink.accept(v);
        case Err<Customer>(var e) -> log.warn("skip line", e);
    }
}).toList();
```

Libraries: Vavr `Try`, `Either`; but a 10-line sealed interface is often enough and avoids a dependency.

### d) Use a loop

If the method must propagate a checked exception to its caller, a `for` loop is the honest choice.

## 7.2 Null handling

```java
// Remove nulls
list.stream().filter(Objects::nonNull)...

// Nullable single value into a stream (9)
Stream.ofNullable(maybeNull).map(...)

// Nullable collection
Optional.ofNullable(maybeNullList).stream().flatMap(List::stream)...

// Sorting with nulls
.sorted(Comparator.comparing(Customer::country, Comparator.nullsLast(Comparator.naturalOrder())))
```

Know which terminal ops reject null: `toUnmodifiableList`, `toMap` values, `findFirst` on a null element (NPE), `Collectors.groupingBy` with a null key (NPE).

## 7.3 Higher-order composition

```java
// Build a pipeline of validation rules from configuration
List<Predicate<Order>> rules = List.of(
        o -> o.total().signum() > 0,
        o -> !o.lines().isEmpty(),
        o -> o.customer() != null);

Predicate<Order> allRules = rules.stream().reduce(x -> true, Predicate::and);
List<Order> valid = orders.stream().filter(allRules).toList();

// Compose transformations
List<UnaryOperator<String>> steps = List.of(String::strip, String::toLowerCase, s -> s.replace(' ', '-'));
Function<String, String> slugify = steps.stream()
        .map(op -> (Function<String, String>) op)
        .reduce(Function.identity(), Function::andThen);
```

## 7.4 Sealed types + pattern matching in pipelines *(21)*

```java
sealed interface PaymentEvent permits Authorized, Captured, Refunded {}
record Authorized(String id, BigDecimal amount) implements PaymentEvent {}
record Captured(String id, BigDecimal amount) implements PaymentEvent {}
record Refunded(String id, BigDecimal amount) implements PaymentEvent {}

BigDecimal net = events.stream()
        .map(e -> switch (e) {                     // exhaustive: compiler checks all cases
            case Captured(_, var amt)  -> amt;            // unnamed pattern `_` (22)
            case Refunded(_, var amt)  -> amt.negate();
            case Authorized _          -> BigDecimal.ZERO;
        })
        .reduce(BigDecimal.ZERO, BigDecimal::add);
```

Adding a new event type makes this code fail to compile until it is handled: a safer event-sourcing projection than `instanceof` chains.

## 7.5 Event-sourcing projection with a stream

```java
record Account(String id, BigDecimal balance, boolean closed) {
    static Account empty(String id) { return new Account(id, BigDecimal.ZERO, false); }

    Account apply(AccountEvent e) {
        return switch (e) {
            case Deposited d -> new Account(id, balance.add(d.amount()), closed);
            case Withdrawn w -> new Account(id, balance.subtract(w.amount()), closed);
            case Closed c    -> new Account(id, balance, true);
        };
    }
}

// Rebuild state: sequential, ordered fold
Account current = eventStore.load(accountId).stream()
        .reduce(Account.empty(accountId), Account::apply, (a, b) -> { throw new UnsupportedOperationException(); });

// Or every intermediate state (audit/history view) with a Gatherer (24)
List<Account> history = eventStore.load(accountId).stream()
        .gather(Gatherers.scan(() -> Account.empty(accountId), Account::apply))
        .toList();
```

The three-arg `reduce` with a throwing combiner documents "sequential only". `Gatherers.fold` expresses that directly.

## 7.6 Recursion and trees

```java
// Flatten a hierarchy (e.g. categories, org chart) depth-first
record Category(String name, List<Category> children) {
    Stream<Category> flatten() {
        return Stream.concat(Stream.of(this), children.stream().flatMap(Category::flatten));
    }
}

// Breadth-first with iterate (9)
Stream.iterate(List.of(root), level -> !level.isEmpty(),
               level -> level.stream().flatMap(c -> c.children().stream()).toList())
      .forEach(level -> System.out.println(level.size()));
```

Very deep trees can blow the stack with recursive `flatMap`; use an explicit `Deque` and `mapMulti`, or a loop.

## 7.7 Memoisation and laziness with `Supplier`

```java
// Expensive lookup evaluated at most once and only if needed
Supplier<Map<String, Rate>> rates = memoize(() -> rateService.loadAll());

static <T> Supplier<T> memoize(Supplier<T> s) {
    return new Supplier<>() {
        private volatile T value;
        public T get() {
            T v = value;
            if (v == null) synchronized (this) { if ((v = value) == null) value = v = s.get(); }
            return v;
        }
    };
}
```

Java 25 previews `StableValue` for exactly this (renamed `LazyConstant` in Java 26, still preview).
