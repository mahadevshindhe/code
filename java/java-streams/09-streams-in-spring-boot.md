# 9. Streams in Spring Boot and the Spring Ecosystem

[← Performance](08-performance-and-pitfalls.md) · [Index](README.md) · [Next: Hibernate & JPA →](10-streams-in-hibernate-and-jpa.md)

Spring uses `java.util.stream` in three ways:

1. **Data access** returns lazy streams over DB cursors (Spring Data JPA/JDBC/MongoDB, `JdbcTemplate`, `JdbcClient`).
2. **Framework internals and extension points** expose beans, annotations and properties as streams (`ObjectProvider`, `MergedAnnotations`, `Streamable`).
3. **Application code** uses streams to map entities to DTOs, aggregate, validate and build responses.

## 9.1 Spring Data repository return types

| Return type | Loads | Needs transaction while consuming | Close? |
|-------------|-------|-----------------------------------|--------|
| `List<T>` | Everything | No | No |
| `Streamable<T>` | Everything (it's an `Iterable` with stream helpers) | No | No |
| `Stream<T>` | **Lazily, row by row from a cursor** | **Yes** | **Yes** |
| `Page<T>` / `Slice<T>` | One page (+ `count` query for `Page`) | No | No |
| `Window<T>` *(Spring Data 3.1)* | One window, keyset or offset scrolling | No | No |

### 9.1.1 `Stream<T>` query methods

```java
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    @QueryHints(@QueryHint(name = "org.hibernate.fetchSize", value = "500"))   // HibernateHints.HINT_FETCH_SIZE
    @Query("select o from OrderEntity o where o.createdAt >= :since")
    Stream<OrderEntity> streamCreatedSince(Instant since);

    // DTO projection: no entities in the persistence context at all
    @Query("select new com.acme.report.OrderRow(o.id, o.customer.name, o.total) from OrderEntity o where o.status = :s")
    Stream<OrderRow> streamRows(OrderStatus s);
}
```

```java
@Service
@RequiredArgsConstructor
class OrderExportService {
    private final OrderRepository repo;
    private final EntityManager em;

    @Transactional(readOnly = true)                    // 1. connection stays open while streaming
    public void exportSince(Instant since, Writer out) {
        try (Stream<OrderEntity> orders = repo.streamCreatedSince(since)) {   // 2. always close
            orders.forEach(o -> {
                write(out, OrderCsv.from(o));
                em.detach(o);                          // 3. keep the persistence context small
            });
        }
    }
}
```

What goes wrong without each step:

1. **No transaction** → `InvalidDataAccessApiUsageException: You're trying to execute a streaming query method without a surrounding transaction that keeps the connection open`.
2. **Not closed** → cursor and connection held until the transaction ends; with many calls, pool exhaustion.
3. **No detach / clear** → every entity stays in the first-level cache: memory grows linearly, exactly what streaming was supposed to avoid. Prefer DTO projections, which skip this problem.

Plus the driver must actually stream (fetch size, see [chapter 10](10-streams-in-hibernate-and-jpa.md)). On MySQL without the right settings the driver silently reads the **entire result set into memory** first.
### 9.1.2 Batching writes while streaming

```java
@Transactional
public void reprice(Instant since) {
    try (Stream<OrderEntity> s = repo.streamCreatedSince(since)) {
        s.gather(Gatherers.windowFixed(500)).forEach(batch -> {      // Java 24+
            batch.forEach(o -> o.setTotal(pricing.recalc(o)));
            em.flush();                                               // send UPDATEs as a JDBC batch
            em.clear();                                               // free memory
        });
    }
}
```

Requires `spring.jpa.properties.hibernate.jdbc.batch_size=500` and `order_updates=true`. With **MySQL streaming result sets** you can't issue other statements on the same connection while the cursor is open; flush to a second connection or use keyset pagination (`Window`) for read-modify-write jobs.

### 9.1.3 `Streamable` and custom collection types

```java
interface ProductRepository extends Repository<Product, Long> {
    Streamable<Product> findByCategory(String category);
    Products findByBrand(String brand);           // custom wrapper type, see below
}

// Repository can return a type that wraps Streamable (has a constructor or static of/valueOf taking Streamable)
@RequiredArgsConstructor(staticName = "of")
class Products implements Streamable<Product> {
    private final Streamable<Product> delegate;
    public Iterator<Product> iterator() { return delegate.iterator(); }

    public BigDecimal totalStockValue() {
        return stream().map(Product::stockValue).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}

// Streamable composes without collecting
Streamable<Product> result = repo.findByCategory("books").and(repo.findByCategory("music"));
```

`Page<T>` and `Slice<T>` extend `Streamable<T>`, so `page.stream()`, `page.map(...)`, `page.filter(...)` work directly, and `page.map(dto)` keeps the paging metadata.

```java
@GetMapping("/orders")
Page<OrderDto> list(Pageable pageable) {
    return repo.findAll(pageable).map(OrderDto::from);   // Page.map keeps totalElements etc.
}
```

### 9.1.4 Scrolling with `Window` (keyset) instead of a long-lived cursor

```java
interface UserRepository extends Repository<User, Long> {
    Window<User> findFirst1000ByActiveTrueOrderByIdAsc(ScrollPosition position);
}

// WindowIterator turns windows into a lazy iterator; wrap it as a Stream
WindowIterator<User> it = WindowIterator
        .of(pos -> repo.findFirst1000ByActiveTrueOrderByIdAsc(pos))
        .startingAt(ScrollPosition.keyset());

Stream<User> users = StreamSupport.stream(
        Spliterators.spliteratorUnknownSize(it, Spliterator.ORDERED | Spliterator.NONNULL), false);
```

| | `Stream<T>` cursor | `Window`/keyset |
|---|---|---|
| Connection held | Whole run | Per window |
| Transaction | One long one | Short ones (safer for large jobs) |
| Consistency | Snapshot (per isolation) | Rows changing between windows may be seen/missed |
| Restartable | No | Yes, from last key |
| Driver tuning | Required (fetch size) | Not needed |

For large production jobs prefer **keyset windows** or Spring Batch. Use `Stream<T>` for exports that fit in one transaction.

## 9.2 Plain JDBC: `JdbcTemplate.queryForStream` and `JdbcClient`

```java
// JdbcTemplate (5.3+)
try (Stream<Order> s = jdbcTemplate.queryForStream(
        "select id, total from orders where created_at >= ?", orderRowMapper, since)) {
    s.forEach(publisher::publish);
}

// JdbcClient (Spring Framework 6.1+, Boot 3.2+)
try (Stream<OrderRow> rows = jdbcClient.sql("select id, total from orders where status = :s")
        .param("s", "PAID")
        .query(OrderRow.class)             // maps columns to record components
        .stream()) {
    return rows.map(OrderRow::total).reduce(BigDecimal.ZERO, BigDecimal::add);
}
```

Configure fetch size via `jdbcTemplate.setFetchSize(...)` or `spring.jdbc.template.fetch-size`. Same transaction/close rules as above (a connection is held until the stream is closed).

## 9.3 Streaming HTTP responses

```java
@GetMapping(value = "/export/orders.csv", produces = "text/csv")
ResponseEntity<StreamingResponseBody> export(@RequestParam Instant since) {
    StreamingResponseBody body = out -> {
        var writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        // StreamingResponseBody runs on an async thread: open the transaction HERE, not in the controller
        txTemplate.executeWithoutResult(status -> {
            try (Stream<OrderRow> rows = repo.streamRows(OrderStatus.PAID)) {
                rows.map(OrderRow::toCsv).forEach(line -> writeLine(writer, line));
            }
        });
        writer.flush();
    };
    return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=orders.csv")
            .body(body);
}
```

- A `@Transactional` on the controller method does **not** cover the async writer thread.
- Configure `spring.mvc.async.request-timeout` for long exports.
- With virtual threads (`spring.threads.virtual.enabled=true`, Boot 3.2+) a plain blocking loop on the request thread is also fine.

## 9.4 Spring Framework internals that hand you streams

### `ObjectProvider<T>`: plug-in style bean discovery

```java
@Service
class PaymentRouter {
    private final List<PaymentGateway> gateways;

    PaymentRouter(ObjectProvider<PaymentGateway> provider) {
        this.gateways = provider.orderedStream().toList();      // respects @Order / Ordered / @Priority
    }

    PaymentGateway route(Payment p) {
        return gateways.stream()
                .filter(g -> g.supports(p.method()))
                .findFirst()
                .orElseThrow(() -> new UnsupportedPaymentException(p.method()));
    }
}
```

Spring Boot auto-configuration uses the same pattern everywhere, e.g. `ObjectProvider<XxxCustomizer> customizers` → `customizers.orderedStream().forEach(c -> c.customize(builder))` (`RestClientCustomizer`, `JacksonBuilderCustomizer`, `WebClientCustomizer`, ...). That is why your own customizer beans "just apply".

### Map-based strategy injection

```java
@Component
class NotificationDispatcher {
    private final Map<Channel, Notifier> byChannel;

    NotificationDispatcher(List<Notifier> notifiers) {
        this.byChannel = notifiers.stream()
                .collect(Collectors.toMap(Notifier::channel, Function.identity(),
                        (a, b) -> { throw new IllegalStateException("Two notifiers for " + a.channel()); },
                        () -> new EnumMap<>(Channel.class)));
    }
}
```

Fail fast at startup on duplicates: a merge function that throws gives a clearer message than the default.

### Annotations and metadata

```java
// MergedAnnotations understands meta-annotations and @AliasFor
Set<String> roles = MergedAnnotations.from(method, SearchStrategy.TYPE_HIERARCHY)
        .stream(RequiresRole.class)
        .map(a -> a.getString("value"))
        .collect(Collectors.toSet());
```

### Security

```java
Set<String> roles = authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .filter(a -> a.startsWith("ROLE_"))
        .collect(Collectors.toUnmodifiableSet());

// JWT → authorities converter (resource server)
Converter<Jwt, Collection<GrantedAuthority>> converter = jwt ->
        Optional.ofNullable(jwt.getClaimAsStringList("roles")).orElse(List.of()).stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                .collect(Collectors.toList());
```

### Validation errors → RFC 9457 problem details

```java
@ExceptionHandler(MethodArgumentNotValidException.class)
ProblemDetail onInvalid(MethodArgumentNotValidException ex) {
    var pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
    pd.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
            .collect(Collectors.groupingBy(FieldError::getField, LinkedHashMap::new,
                     Collectors.mapping(FieldError::getDefaultMessage, Collectors.toList()))));
    return pd;
}
```

### Configuration properties

```java
@ConfigurationProperties("app.tenants")
record TenantProps(Map<String, Tenant> tenants) {
    Set<String> activeIds() {
        return tenants.entrySet().stream()
                .filter(e -> e.getValue().enabled())
                .map(Map.Entry::getKey)
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
```

## 9.5 Spring Batch

Spring Batch is the production answer to "stream millions of rows, process, write in chunks, restart on failure".

| Reader | Built on |
|--------|----------|
| `JpaCursorItemReader` | `Query.getResultStream().iterator()` — JPA streaming |
| `JdbcCursorItemReader` | Open JDBC `ResultSet` |
| `JpaPagingItemReader`, `JdbcPagingItemReader` | Pages (prefer keyset `sortKeys`) |
| `RepositoryItemReader` | Spring Data paging |
| `IteratorItemReader` | Any `Iterator` — so any `stream.iterator()` |

```java
@Bean
Step exportStep(JobRepository jobs, PlatformTransactionManager tx, EntityManagerFactory emf) {
    var reader = new JpaCursorItemReaderBuilder<OrderEntity>()
            .name("orderReader")
            .entityManagerFactory(emf)
            .queryString("select o from OrderEntity o where o.status = 'PAID' order by o.id")
            .build();

    ItemProcessor<OrderEntity, OrderRow> processor = OrderRow::from;

    return new StepBuilder("export", jobs)
            .<OrderEntity, OrderRow>chunk(1000, tx)
            .reader(reader)
            .processor(processor)
            .writer(chunk -> csvWriter.write(chunk.getItems().stream().map(OrderRow::toCsv).toList()))
            .build();
}
```

Streams vs Batch: a `Stream<T>` pipeline is fine for a job that runs in seconds and can simply be re-run. Choose Spring Batch when you need restartability, skip/retry policies, chunk transactions, partitioning or job metadata.

## 9.6 Reactive (WebFlux / Reactor) vs Java streams

| | `java.util.stream.Stream` | `reactor.core.publisher.Flux` |
|---|---|---|
| Model | Pull, synchronous | Push, asynchronous, non-blocking |
| Back-pressure | Implicit (caller pulls) | Explicit (`request(n)`) |
| Time | No notion of time | `delayElements`, `window(Duration)`, `timeout` |
| Errors | Exceptions | `onError` signals, `retry`, `onErrorResume` |
| Reuse | Single use | Cold publishers are re-subscribable |
| Use in | Spring MVC, batch, domain logic | WebFlux, R2DBC, reactive Kafka |

```java
// Stream → Flux: pass a Supplier so each subscriber gets a fresh stream; Reactor closes it on completion
Flux<OrderRow> flux = Flux.fromStream(() -> jdbcClient.sql(sql).query(OrderRow.class).stream())
        .subscribeOn(Schedulers.boundedElastic());     // blocking JDBC off the event loop

// Flux → Stream (blocking!) – only at the edge, never inside WebFlux handlers
try (Stream<Event> s = flux.toStream()) { ... }
```

Within a single reactive pipeline it is fine to use streams on **in-memory collections** (`Mono.map(list -> list.stream().filter(...).toList())`). It is not fine to run a blocking DB stream on a Netty event-loop thread.

## 9.7 Spring Data MongoDB and Redis

```java
// MongoTemplate.stream: cursor-backed java.util.stream.Stream (Spring Data MongoDB 3+). Close it.
try (Stream<AuditDoc> docs = mongoTemplate.stream(
        Query.query(Criteria.where("ts").gte(since)).cursorBatchSize(1000), AuditDoc.class)) {
    docs.map(AuditDoc::toEvent).forEach(sink::accept);
}

// Repository method
interface AuditRepo extends MongoRepository<AuditDoc, String> {
    Stream<AuditDoc> findByTenant(String tenant);       // also must be closed
}
```

Redis: `RedisTemplate.scan(ScanOptions)` returns a `Cursor<K>` (closeable iterator). `Cursor.stream()` exists on newer versions; otherwise wrap with `Spliterators.spliteratorUnknownSize`. Never use `KEYS *` in production.
