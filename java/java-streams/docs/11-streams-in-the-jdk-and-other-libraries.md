# 11. Streams in the JDK and Other Libraries

[← Hibernate & JPA](10-streams-in-hibernate-and-jpa.md) · [Index](README.md) · [Next: Checklist & Q&A →](12-architect-checklist-and-qa.md)

## 11.1 JDK APIs that return streams

| API | Since | Close? | Example |
|-----|-------|--------|---------|
| `Files.lines(path)` | 8 | ✅ | Count error lines in a log |
| `Files.list(dir)`, `Files.walk(dir, depth)`, `Files.find(...)` | 8 | ✅ | Find large files |
| `BufferedReader.lines()` | 8 | close the reader | |
| `String.lines()` | 11 | — | Split multi-line text |
| `String.chars()`, `codePoints()` | 8 | — | |
| `Pattern.splitAsStream(s)` | 8 | — | |
| `Pattern.asPredicate()`, `asMatchPredicate()` | 8 / 11 | — | `filter(EMAIL.asMatchPredicate())` |
| `Matcher.results()` | 9 | — | All matches as `MatchResult` |
| `Scanner.tokens()`, `findAll(pattern)` | 9 | close scanner | |
| `LocalDate.datesUntil(end, period)` | 9 | — | Every Monday in a quarter |
| `Optional.stream()` | 9 | — | |
| `ServiceLoader.load(X.class).stream()` | 9 | — | Inspect providers without instantiating them |
| `StackWalker.getInstance().walk(s -> ...)` | 9 | — | Find the caller class cheaply |
| `ProcessHandle.allProcesses()`, `.children()`, `.descendants()` | 9 | — | |
| `NetworkInterface.networkInterfaces()`, `inetAddresses()` | 9 | — | |
| `HttpResponse.BodyHandlers.ofLines()` | 11 | ✅ | Stream NDJSON / SSE lines |
| `JarFile.versionedStream()`, `ZipFile.stream()` | 9 / 8 | close the file | |
| `BitSet.stream()` | 8 | — | Indices of set bits |
| `Random.ints()`, `RandomGenerator.doubles()` | 8 / 17 | — | |
| `Arrays.stream`, `Collection.stream`, `Map.entrySet().stream()` | 8 | — | |
| `SequencedCollection.reversed().stream()` | 21 | — | Iterate a `List`/`LinkedHashSet` backwards |
| `Stream.gather` + `Gatherers` | 24 | — | [Chapter 4](04-gatherers.md) |

```java
// Largest 10 files under a directory
try (Stream<Path> paths = Files.walk(root)) {
    paths.filter(Files::isRegularFile)
         .map(p -> Map.entry(p, size(p)))
         .sorted(Map.Entry.<Path, Long>comparingByValue().reversed())
         .limit(10)
         .forEach(e -> System.out.printf("%,d %s%n", e.getValue(), e.getKey()));
}

// Caller class without creating a full stack trace
Class<?> caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
        .walk(frames -> frames.skip(1).findFirst().map(StackWalker.StackFrame::getDeclaringClass).orElseThrow());

// Plugin discovery without instantiating providers that don't qualify
List<Exporter> exporters = ServiceLoader.load(Exporter.class).stream()
        .filter(p -> p.type().isAnnotationPresent(Enabled.class))
        .map(ServiceLoader.Provider::get)
        .toList();

// Every Monday in Q1
List<LocalDate> mondays = LocalDate.of(2026, 1, 1)
        .datesUntil(LocalDate.of(2026, 4, 1))
        .filter(d -> d.getDayOfWeek() == DayOfWeek.MONDAY)
        .toList();

// Streaming HTTP lines (e.g. NDJSON) with the JDK client
HttpResponse<Stream<String>> resp = http.send(request, HttpResponse.BodyHandlers.ofLines());
try (Stream<String> lines = resp.body()) {
    lines.map(json::toEvent).forEach(handler::accept);
}
```

## 11.2 Jackson: streaming large JSON arrays

Parsing a 2 GB JSON array into a `List` will OOM. Read it element by element and expose it as a stream:

```java
static <T> Stream<T> jsonArrayStream(ObjectMapper mapper, InputStream in, Class<T> type) throws IOException {
    JsonParser parser = mapper.createParser(in);
    if (parser.nextToken() != JsonToken.START_ARRAY) throw new IllegalArgumentException("expected array");
    parser.nextToken();                                           // move to first element
    MappingIterator<T> it = mapper.readValues(parser, type);
    return StreamSupport.stream(Spliterators.spliteratorUnknownSize(it, Spliterator.ORDERED), false)
            .onClose(() -> { try { it.close(); } catch (IOException e) { throw new UncheckedIOException(e); } });
}

try (Stream<Trade> trades = jsonArrayStream(mapper, Files.newInputStream(file), Trade.class)) {
    trades.filter(Trade::isSettled).gather(Gatherers.windowFixed(1000)).forEach(repo::saveAll);
}
```

`MappingIterator.readAll()` exists but loads everything; use the iterator for big inputs.

## 11.3 Kafka

- **Kafka Streams** (`KStream`, `KTable`) is a distributed stream-processing library. The name is the only thing it shares with `java.util.stream`: it is unbounded, stateful (RocksDB stores), fault-tolerant and partitioned.
- Inside a plain consumer, `java.util.stream` is handy for the batch you just polled:

```java
ConsumerRecords<String, OrderEvent> records = consumer.poll(Duration.ofMillis(500));
Map<String, List<OrderEvent>> byOrder = StreamSupport.stream(records.spliterator(), false)
        .map(ConsumerRecord::value)
        .collect(Collectors.groupingBy(OrderEvent::orderId));
```

- Spring Kafka batch listeners receive `List<ConsumerRecord<K,V>>`; use streams to filter/group, but commit offsets only after the whole batch is handled.

## 11.4 Guava, Vavr, jOOQ, others

| Library | Stream-related features |
|---------|-------------------------|
| **Guava** | `Streams.zip`, `Streams.mapWithIndex`, `Streams.findLast`, `Streams.stream(Iterable/Optional)`; collectors `ImmutableList.toImmutableList()`, `ImmutableMap.toImmutableMap`, `Multimaps.toMultimap` |
| **Vavr** | Persistent, reusable `io.vavr.collection.Stream` (lazy linked list, *can* be traversed many times), `Try`, `Either`, `Tuple`, `zip`, `sliding`, `groupBy` |
| **jOOQ** | `ResultQuery.fetchStream()` / `stream()` (lazy, must be closed), `fetchLazy()` cursor, `Records.mapping(...)` collectors for nested records |
| **Eclipse Collections** | Eager, primitive-specialised collections with `select`/`collect`/`groupBy` that avoid stream overhead |
| **StreamEx / jOOλ** | Extra ops (`zip`, `pairMap`, `distinct(key)`, windowing). Mostly superseded by Gatherers in Java 24+ |
| **Project Reactor / RxJava** | Push-based reactive streams with back-pressure ([chapter 9.6](09-streams-in-spring-boot.md#96-reactive-webflux--reactor-vs-java-streams)) |
| **Apache Spark / Flink / Beam** | Same functional vocabulary (`map`, `filter`, `reduceByKey`) applied to distributed datasets |

```java
// jOOQ lazy stream
try (Stream<OrderRecord> s = ctx.selectFrom(ORDERS).where(ORDERS.STATUS.eq("PAID")).fetchSize(1000).stream()) {
    s.map(r -> r.into(OrderDto.class)).forEach(out::write);
}

// Guava immutable collectors
ImmutableMap<String, Customer> byId = customers.stream()
        .collect(ImmutableMap.toImmutableMap(Customer::id, Function.identity()));
```

## 11.5 Microservice patterns that lean on streams

```java
// API composition: fan out, then join in memory
record OrderView(Order order, Customer customer, List<Shipment> shipments) {}

List<OrderView> views(List<Order> orders) {
    Set<String> customerIds = orders.stream().map(Order::customerId).collect(Collectors.toSet());
    Map<String, Customer> customers = customerClient.findAll(customerIds).stream()
            .collect(Collectors.toMap(Customer::id, Function.identity()));
    Map<String, List<Shipment>> shipments = shippingClient.findByOrders(orders.stream().map(Order::id).toList())
            .stream().collect(Collectors.groupingBy(Shipment::orderId));

    return orders.stream()
            .map(o -> new OrderView(o, customers.get(o.customerId()), shipments.getOrDefault(o.id(), List.of())))
            .toList();
}
```

This is the in-memory hash join that prevents N+1 **remote** calls: collect ids → one batch call per dependency → index with `toMap`/`groupingBy` → assemble.

```java
// Outbox relay: read pending events in batches, publish, mark sent
try (Stream<OutboxEvent> pending = outboxRepo.streamPending()) {
    pending.gather(Gatherers.windowFixed(100)).forEach(batch -> {
        batch.forEach(e -> kafka.send(e.topic(), e.key(), e.payload()));
        outboxRepo.markSent(batch.stream().map(OutboxEvent::id).toList());
    });
}
```
