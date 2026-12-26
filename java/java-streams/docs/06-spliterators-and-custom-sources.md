# 6. Spliterators and Custom Sources

[← Parallel](05-parallel-streams.md) · [Index](README.md) · [Next: Functional Patterns →](07-functional-patterns-and-exceptions.md)

## 6.1 The `Spliterator` contract

```java
public interface Spliterator<T> {
    boolean tryAdvance(Consumer<? super T> action);    // give one element, false when done
    default void forEachRemaining(Consumer<? super T> action); // bulk traversal (override for speed)
    Spliterator<T> trySplit();                         // hand off a part for parallelism, or null
    long estimateSize();                               // Long.MAX_VALUE if unknown
    int characteristics();                             // ORDERED, SIZED, NONNULL, ...
}
```

Every stream starts from a `Spliterator`. You need your own when the data comes from something that is not a collection: a paginated REST API, a cursor, a socket, a custom data structure.

## 6.2 Quick ways to build a stream (try these first)

```java
// From an Iterator
Stream<T> s = StreamSupport.stream(
        Spliterators.spliteratorUnknownSize(iterator, Spliterator.ORDERED | Spliterator.NONNULL),
        false);

// From an Iterable
Stream<T> s2 = StreamSupport.stream(iterable.spliterator(), false);

// Iterate with a stop condition (9)
Stream<Page> pages = Stream.iterate(client.first(), Objects::nonNull, p -> p.hasNext() ? client.next(p) : null);

// Generate (unordered, infinite)
Stream<UUID> ids = Stream.generate(UUID::randomUUID).limit(10);
```

## 6.3 Example: lazy stream over a paginated REST API

```java
record Page<T>(List<T> items, String nextCursor) {}

interface PageFetcher<T> { Page<T> fetch(String cursor); }   // cursor null = first page

static <T> Stream<T> paged(PageFetcher<T> fetcher) {
    return Stream.iterate(
                    fetcher.fetch(null),
                    Objects::nonNull,
                    p -> p.nextCursor() == null ? null : fetcher.fetch(p.nextCursor()))
            .flatMap(p -> p.items().stream());
}

// Only as many pages as needed are fetched:
Optional<Invoice> overdue = paged(cursor -> billingApi.invoices(cursor, 100))
        .filter(Invoice::isOverdue)
        .findFirst();
```

## 6.4 Example: hand-written `Spliterator` with batching

A `Spliterator` written from scratch is worth it when you want **parallel splitting** or control over characteristics.

```java
/** Streams rows from a JDBC ResultSet. Close the stream to release the connection. */
final class ResultSetSpliterator<T> extends Spliterators.AbstractSpliterator<T> {
    private final ResultSet rs;
    private final RowMapper<T> mapper;
    private int row;

    ResultSetSpliterator(ResultSet rs, RowMapper<T> mapper) {
        super(Long.MAX_VALUE, ORDERED | NONNULL | IMMUTABLE);
        this.rs = rs; this.mapper = mapper;
    }

    @Override public boolean tryAdvance(Consumer<? super T> action) {
        try {
            if (!rs.next()) return false;
            action.accept(mapper.mapRow(rs, row++));
            return true;
        } catch (SQLException e) {
            throw new IllegalStateException(e);   // or Spring's SQLExceptionTranslator
        }
    }

    static <T> Stream<T> stream(Connection c, PreparedStatement ps, ResultSet rs, RowMapper<T> mapper) {
        return StreamSupport.stream(new ResultSetSpliterator<>(rs, mapper), false)
                .onClose(() -> closeAll(rs, ps, c));   // resource cleanup when the caller closes the stream
    }
}
```

`AbstractSpliterator` provides a `trySplit` that buffers elements in growing arrays so that even unknown-size sources get *some* parallelism. Spring's `JdbcTemplate.queryForStream` is built on exactly this idea (see [chapter 9](09-streams-in-spring-boot.md)).

## 6.5 Example: splittable source (array range)

```java
final class RangeSpliterator implements Spliterator.OfInt {
    private int from; private final int to;
    RangeSpliterator(int from, int to) { this.from = from; this.to = to; }

    @Override public boolean tryAdvance(IntConsumer action) {
        if (from >= to) return false;
        action.accept(from++);
        return true;
    }
    @Override public OfInt trySplit() {
        int mid = (from + to) >>> 1;
        if (mid <= from) return null;
        var prefix = new RangeSpliterator(from, mid);   // hand out the PREFIX to keep ORDERED semantics
        from = mid;
        return prefix;
    }
    @Override public long estimateSize() { return to - from; }
    @Override public int characteristics() {
        return ORDERED | SIZED | SUBSIZED | IMMUTABLE | NONNULL | DISTINCT | SORTED;
    }
    @Override public Comparator<? super Integer> getComparator() { return null; } // natural order
}

int sum = StreamSupport.intStream(new RangeSpliterator(0, 1_000), true).sum();
```

Rules: `trySplit` on an `ORDERED` spliterator must return the **prefix**; a `SORTED` spliterator must implement `getComparator` (return `null` for natural order); a `SIZED` one must report an exact size.

## 6.6 Late binding and fail-fast

- **Late-binding**: the spliterator binds to the source at first traversal, not at creation. `ArrayList.stream()` sees elements added after `stream()` was called but before the terminal op.
- **Fail-fast**: structural modification during traversal → `ConcurrentModificationException` (best effort).
- Concurrent collections (`ConcurrentHashMap`, `CopyOnWriteArrayList`) give **weakly consistent** spliterators: never throw, may or may not see concurrent updates.

## 6.7 Resource-backed streams

| API | Closes what |
|-----|-------------|
| `Files.lines`, `Files.list`, `Files.walk`, `Files.find` | File handle / directory handle |
| `BufferedReader.lines()` | Nothing — close the reader yourself |
| `JdbcTemplate.queryForStream`, `JdbcClient...stream()` | `ResultSet`, `Statement`, connection |
| Spring Data `Stream<T>` repository methods | DB cursor |
| `Query.getResultStream()` (JPA), Hibernate `ScrollableResults` | Cursor |
| `HttpResponse.BodyHandlers.ofLines()` | HTTP body |
| `ZipFile.stream()` | Nothing — close the `ZipFile` |

```java
// Pattern: return a stream to callers but make the close obligation explicit
/** Caller must close the returned stream. */
public Stream<AuditEvent> events(Path file) throws IOException {
    return Files.lines(file).map(AuditEvent::parse);
}

try (var events = auditLog.events(path)) {
    events.filter(AuditEvent::isSecurityRelevant).forEach(siem::send);
}
```

A safer API design keeps the resource inside the method and takes a function:

```java
public <R> R withEvents(Path file, Function<Stream<AuditEvent>, R> work) throws IOException {
    try (var lines = Files.lines(file)) {
        return work.apply(lines.map(AuditEvent::parse));
    }
}

long n = auditLog.withEvents(path, s -> s.filter(AuditEvent::isSecurityRelevant).count());
```

Spring uses the same "callback owns the resource" idea in `JdbcTemplate.query(sql, RowCallbackHandler)` and `TransactionTemplate.execute`.
