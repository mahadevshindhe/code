# 10. Streams in Hibernate and JPA

[← Spring Boot](09-streams-in-spring-boot.md) · [Index](README.md) · [Next: JDK & Libraries →](11-streams-in-the-jdk-and-other-libraries.md)

## 10.1 The APIs

| API | Since | Notes |
|-----|-------|-------|
| `TypedQuery.getResultStream()` | JPA 2.2 | Spec default = `getResultList().stream()` (**not lazy!**). Providers override it |
| Hibernate `SelectionQuery.getResultStream()` / `.stream()` | Hibernate 5.2+/6 | Lazy, backed by `ScrollableResults` |
| Hibernate `query.scroll(ScrollMode.FORWARD_ONLY)` | Hibernate 3+ | Lower-level cursor, explicit `next()`/`get()` |
| `StatelessSession` queries | Hibernate | No persistence context, no dirty checking, no cascades: ideal for bulk reads/writes |

Hibernate's stream is the honest way to process more rows than fit in memory **if** the JDBC driver streams too.

## 10.2 Basic usage

```java
try (Stream<Order> orders = em.createQuery(
                "select o from Order o where o.status = :s order by o.id", Order.class)
        .setParameter("s", Status.PAID)
        .setHint(HibernateHints.HINT_FETCH_SIZE, 1000)       // "org.hibernate.fetchSize"
        .setHint(HibernateHints.HINT_READ_ONLY, true)        // no snapshots for dirty checking
        .getResultStream()) {

    orders.forEach(o -> {
        exporter.write(o);
        em.detach(o);          // or em.clear() every N rows
    });
}
```

Must run inside an active transaction / open `Session`. Closing the stream closes the `ScrollableResults` and the JDBC `ResultSet`.

## 10.3 The fetch size trap per database

The JDBC driver decides whether rows arrive in chunks or all at once.

| Database / driver | What actually streams |
|-------------------|-----------------------|
| **PostgreSQL** (pgJDBC) | Fetch size > 0 **and** autocommit = false (i.e. inside a transaction) **and** `TYPE_FORWARD_ONLY`. Otherwise all rows load at once |
| **MySQL** (Connector/J) | Either `fetchSize = Integer.MIN_VALUE` (row-by-row streaming, connection is busy until closed), or `useCursorFetch=true` in the URL + positive fetch size (server-side cursor) |
| **Oracle** | Default fetch size is 10 (very chatty); set 500–5000. Always streams in chunks |
| **SQL Server** | `selectMethod=cursor` or adaptive buffering (`responseBuffering=adaptive`, default) |
| **H2** | Loads into memory up to `MAX_MEMORY_ROWS`, then spills to disk |

Global setting: `spring.jpa.properties.hibernate.jdbc.fetch_size=500`.

Verify it really streams: watch heap with a 10M-row table, or check the driver logs. A "stream" that OOMs at the terminal op is usually a driver reading everything.

## 10.4 Memory: the persistence context is the second trap

Even with a streaming driver, each managed entity stays in the first-level cache until the session ends.

| Technique | Effect |
|-----------|--------|
| DTO / record projection (`select new ...Row(...)`) | No entities, nothing managed. **Best for reads** |
| `HINT_READ_ONLY` | No dirty-checking snapshots (still in the context) |
| `em.detach(e)` per row / `em.clear()` every N | Releases entities |
| `StatelessSession` | No context at all |

```java
// Hibernate StatelessSession: bulk export without a persistence context
try (StatelessSession ss = sessionFactory.openStatelessSession()) {
    Transaction tx = ss.beginTransaction();
    try (Stream<Order> s = ss.createSelectionQuery("from Order where status = :s", Order.class)
            .setParameter("s", Status.PAID)
            .setFetchSize(1000)
            .getResultStream()) {
        s.map(OrderRow::from).forEach(writer::write);
    }
    tx.commit();
}
```

## 10.5 Fetch joins and streams don't mix well

`join fetch` on a **collection** multiplies rows (one row per child). Over a cursor, Hibernate can only assemble a parent correctly from **consecutive** rows, so it depends on ordering by the parent id, and the behaviour has differed between Hibernate versions. Avoid it. Options:

- Stream the parent rows and load children with `@BatchSize` / `hibernate.default_batch_fetch_size`.
- Stream a flat **projection** of parent + child columns and group consecutive rows with a Gatherer (`groupRuns` in [chapter 4](04-gatherers.md)), ordering by parent id.

```java
try (Stream<OrderLineRow> rows = em.createQuery("""
        select new com.acme.OrderLineRow(o.id, l.sku, l.qty)
        from Order o join o.lines l
        order by o.id""", OrderLineRow.class).getResultStream()) {

    rows.gather(groupRuns(OrderLineRow::orderId))          // List<OrderLineRow> per order
        .map(OrderAggregate::fromRows)
        .forEach(sink::accept);
}
```

## 10.6 Streams over entity collections (N+1)

```java
// Looks innocent, issues 1 + N queries if customer.orders is LAZY
customers.stream()
         .flatMap(c -> c.getOrders().stream())
         .map(Order::total)
         .reduce(BigDecimal.ZERO, BigDecimal::add);
```

Fix in the **query**, not the stream: `@EntityGraph(attributePaths = "orders")`, `join fetch`, batch fetching, or an aggregate query (`select sum(o.total) ...`). A stream is never a substitute for doing aggregation in SQL.

## 10.7 Where streams are idiomatic in JPA code

```java
// Entity → DTO mapping
List<OrderDto> dtos = repo.findByStatus(Status.PAID).stream().map(OrderDto::from).toList();

// Collection synchronisation in an aggregate (orphanRemoval = true)
void replaceLines(List<LineCmd> cmds) {
    Map<String, LineCmd> bySku = cmds.stream().collect(toMap(LineCmd::sku, identity()));
    lines.removeIf(l -> !bySku.containsKey(l.getSku()));                 // deletes orphans
    lines.forEach(l -> l.setQty(bySku.get(l.getSku()).qty()));           // updates
    Set<String> existing = lines.stream().map(OrderLine::getSku).collect(toSet());
    cmds.stream().filter(c -> !existing.contains(c.sku()))
        .map(c -> new OrderLine(this, c.sku(), c.qty()))
        .forEach(lines::add);                                             // inserts
}

// Criteria API: build predicates from optional filters
List<Predicate> predicates = Stream.of(
        Optional.ofNullable(f.status()).map(s -> cb.equal(root.get("status"), s)),
        Optional.ofNullable(f.from()).map(d -> cb.greaterThanOrEqualTo(root.get("createdAt"), d)),
        Optional.ofNullable(f.customer()).map(c -> cb.like(cb.lower(root.get("customerName")), "%" + c.toLowerCase() + "%")))
    .flatMap(Optional::stream)
    .toList();
cq.where(predicates.toArray(Predicate[]::new));
```

The same `Stream.of(optional...).flatMap(Optional::stream)` idea builds Spring Data `Specification`s:

```java
Specification<Order> spec = Stream.of(
                Optional.ofNullable(f.status()).map(OrderSpecs::hasStatus),
                Optional.ofNullable(f.from()).map(OrderSpecs::createdAfter))
        .flatMap(Optional::stream)
        .reduce(Specification.unrestricted(), Specification::and);  // where((Specification) null) / allOf on older versions
```

## 10.8 Checklist

- [ ] Inside a transaction, stream closed with try-with-resources.
- [ ] Driver actually streams (fetch size, autocommit, MySQL flags).
- [ ] Projection or detach/clear/`StatelessSession` to bound memory.
- [ ] No collection fetch joins on a streamed query.
- [ ] `ORDER BY` a unique key when grouping or when the job must be deterministic.
- [ ] Long-running? Consider keyset pagination or Spring Batch instead of one giant transaction (locks, MVCC bloat, replication lag).
