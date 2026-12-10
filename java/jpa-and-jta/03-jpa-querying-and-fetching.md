# 3. Querying and Fetching

[← Mapping](02-jpa-mapping.md) · [Index](README.md) · [Next: Concurrency & Caching →](04-jpa-concurrency-and-caching.md)

## 3.1 Query options at a glance

| API | Type-safe | Dynamic | Portable | Best for |
|-----|-----------|---------|----------|----------|
| `em.find` / `getReference` | ✅ | — | ✅ | Load by PK (uses the 1st/2nd-level cache) |
| JPQL (`createQuery`) | Partly (`TypedQuery`) | String building | ✅ | Most queries |
| `@NamedQuery` | Partly | ❌ | ✅ | Static queries, validated at startup |
| Criteria API | ✅ (with the static metamodel) | ✅ | ✅ | Dynamic filters (search screens) |
| Native SQL | ❌ | ✅ | ❌ | Window functions, CTEs, vendor features, reporting |
| Spring Data derived / `@Query` | ✅ | ❌ | ✅ | Repositories |
| Spring Data `Specification` / Querydsl / jOOQ / Blaze-Persistence | ✅ | ✅ | ✅ | Complex dynamic queries |

## 3.2 JPQL essentials

```java
List<Order> orders = em.createQuery("""
        select o
        from Order o
        join fetch o.customer c
        where o.status = :status
          and o.createdAt >= :since
        order by o.createdAt desc
        """, Order.class)
    .setParameter("status", OrderStatus.OPEN)
    .setParameter("since", Instant.now().minus(7, ChronoUnit.DAYS))
    .getResultList();
```

- Always use **bind parameters**. Concatenating strings causes JPQL/SQL injection and pollutes the plan cache.
- JPQL works on **entities and attributes**, not tables and columns.
- `join` = inner, `left join` = outer, `join fetch` = also loads the association into the entity.
- Aggregates: `count`, `sum`, `avg`, `min`, `max`, `group by`, `having`.
- JPA 3.2 adds `union`, `intersect`, `except`, `cast`, `left`, `right`, `replace`, `||`.

### Bulk update / delete

```java
int n = em.createQuery("update Order o set o.status = :s where o.createdAt < :cutoff")
          .setParameter("s", OrderStatus.ARCHIVED)
          .setParameter("cutoff", cutoff)
          .executeUpdate();
```

Bulk statements **skip the persistence context**: no dirty checking, no cascades, no lifecycle callbacks, no `@Version` increment unless you set it, and no 2nd-level cache invalidation for individual entities. Run them in their own transaction, or call `em.clear()` afterward.

## 3.3 Projections: read models without entities

Load entities only when you intend to **change** them. For reads, project.

```java
// Constructor expression → record DTO
List<OrderSummary> list = em.createQuery("""
        select new com.acme.order.OrderSummary(o.id, o.orderNumber, c.name, o.total.amount)
        from Order o join o.customer c
        where o.status = :status
        """, OrderSummary.class)
    .setParameter("status", OrderStatus.OPEN)
    .getResultList();

public record OrderSummary(Long id, String number, String customer, BigDecimal total) { }
```

Benefits: no dirty-checking snapshot, no proxies, less memory, and a smaller SELECT. Spring Data also supports interface and record projections in repository methods.

**Architectural pattern:** **CQRS-lite**. Use entities on the command side and DTO projections or native SQL on the query side, both against the same database.

## 3.4 Fetch types and defaults

| Mapping | JPA default | Recommended |
|---------|-------------|-------------|
| `@ManyToOne`, `@OneToOne` | **EAGER** | LAZY |
| `@OneToMany`, `@ManyToMany`, `@ElementCollection` | LAZY | LAZY |
| Basic attributes | EAGER | EAGER (lazy basics need bytecode enhancement) |

`FetchType.EAGER` is **static** and cannot be switched off per query. It usually adds a secondary SELECT per row (N+1) or huge joins. Make everything LAZY, then **fetch dynamically per use case**.

## 3.5 The N+1 problem

```java
List<Order> orders = em.createQuery("select o from Order o", Order.class).getResultList(); // 1 query
for (Order o : orders) {
    o.getCustomer().getName();   // +1 query per order → N+1
}
```

Detect it:
- Enable SQL logging in dev (`spring.jpa.show-sql`, or `org.hibernate.SQL=DEBUG`), plus `hibernate.generate_statistics`.
- Assert query counts in tests (`datasource-proxy`, Hypersistence Utils `SQLStatementCountValidator`).
- APM traces in production that show repeated identical SELECTs.

Fix it (pick per use case):

| Technique | How | When |
|-----------|-----|------|
| Fetch join | `join fetch o.customer` | To-one, or one collection. Most common fix. |
| Entity graph | `@EntityGraph` / `jakarta.persistence.fetchgraph` hint | Reuse the same query with different fetch plans |
| Batch fetching | Hibernate `@BatchSize(size=50)` or `hibernate.default_batch_fetch_size=50` | Global safety net: N+1 becomes N/50+1 |
| `SUBSELECT` fetch | Hibernate `@Fetch(FetchMode.SUBSELECT)` | Collections of every parent loaded by the previous query |
| DTO projection | `select new ...` | Read-only screens |

### Entity graphs

```java
@Entity
@NamedEntityGraph(name = "Order.withLines",
    attributeNodes = { @NamedAttributeNode("customer"),
                       @NamedAttributeNode(value = "lines", subgraph = "lines") },
    subgraphs = @NamedSubgraph(name = "lines", attributeNodes = @NamedAttributeNode("product")))
public class Order { ... }

EntityGraph<?> g = em.getEntityGraph("Order.withLines");
Order o = em.find(Order.class, id, Map.of("jakarta.persistence.fetchgraph", g));
```

- `fetchgraph`: attributes in the graph are EAGER, everything else LAZY.
- `loadgraph`: attributes in the graph are EAGER, everything else uses its mapping default.
- Spring Data: `@EntityGraph(attributePaths = {"customer", "lines"})` on a repository method.

### Fetching multiple collections

Fetch-joining two `List` collections throws `MultipleBagFetchException`. Switching to `Set` makes the error go away but produces a **Cartesian product** (rows = lines × payments). Instead:

```java
List<Order> orders = em.createQuery(
        "select distinct o from Order o left join fetch o.lines where o.id in :ids", Order.class)
    .setParameter("ids", ids).getResultList();
em.createQuery(
        "select distinct o from Order o left join fetch o.payments where o in :orders", Order.class)
    .setParameter("orders", orders).getResultList();   // same instances, 2nd collection now loaded
```

## 3.6 Pagination

```java
em.createQuery("select o from Order o order by o.id", Order.class)
  .setFirstResult(page * size)
  .setMaxResults(size)
  .getResultList();
```

- **Pagination + collection fetch join** warns `HHH90003004: firstResult/maxResults specified with collection fetch; applying in memory`. The provider loads **everything** and pages in memory. Instead, (1) page the ids, then (2) fetch entities by `id in :ids` with the join fetch. Or set `hibernate.query.fail_on_pagination_over_collection_fetch=true` so it fails fast.
- OFFSET gets slow at deep pages. Use **keyset (seek) pagination** (`where o.id > :lastId order by o.id limit :n`) for feeds and exports. Hibernate 6.5+ has `KeyedPage`. Spring Data 3.1+ has `ScrollPosition` / `Window`.
- `Page<T>` in Spring Data runs an extra `count` query. Use `Slice<T>` when the total is not needed.

## 3.7 Criteria API for dynamic queries

```java
CriteriaBuilder cb = em.getCriteriaBuilder();
CriteriaQuery<Order> q = cb.createQuery(Order.class);
Root<Order> o = q.from(Order.class);

List<Predicate> p = new ArrayList<>();
if (filter.status() != null)   p.add(cb.equal(o.get(Order_.status), filter.status()));
if (filter.minTotal() != null) p.add(cb.ge(o.get(Order_.total).get(Money_.amount), filter.minTotal()));

q.select(o).where(p.toArray(Predicate[]::new)).orderBy(cb.desc(o.get(Order_.createdAt)));
List<Order> result = em.createQuery(q).setMaxResults(100).getResultList();
```

`Order_` is the **static metamodel**, generated by `hibernate-jpamodelgen` (annotation processor). It gives compile-time safety when attributes are renamed.

## 3.8 Native queries

```java
List<Object[]> rows = em.createNativeQuery("""
        select c.id, c.name, sum(o.total_amount) over (partition by c.id) as lifetime
        from customer c join orders o on o.customer_id = c.id
        """).getResultList();
```

- Map results with `@SqlResultSetMapping` / `@ConstructorResult`, a `Tuple`, or Hibernate `TupleTransformer`.
- Native SQL that **modifies** tables does not sync the persistence context. Flush before it, and clear or refresh after.
- Hibernate's auto-flush before native queries is conservative. Call `flush()` explicitly when it matters.

## 3.9 Streaming large results

```java
try (Stream<Order> s = em.createQuery("select o from Order o", Order.class)
        .setHint("org.hibernate.fetchSize", 500)   // JDBC fetch size: required on MySQL/Postgres to really stream
        .getResultStream()) {
    s.forEach(this::export);
}
```

Every row still enters the persistence context. Use read-only hints (`org.hibernate.readOnly`) or a `StatelessSession`, or `detach` entities as you go. Better still, stream **DTOs**.

## 3.10 Read-only optimizations

- Spring `@Transactional(readOnly = true)`: sets Hibernate `FlushMode.MANUAL` and read-only sessions (no dirty-check snapshots). It can also route to read replicas with `AbstractRoutingDataSource` / `LazyConnectionDataSourceProxy`.
- Query hint `org.hibernate.readOnly = true` per query.
- `@Immutable` (Hibernate) on reference-data entities.
