# 5. Performance Engineering and Pitfalls

[← Concurrency & Caching](04-jpa-concurrency-and-caching.md) · [Index](README.md) · [Next: JTA Architecture →](06-jta-architecture.md)

## 5.1 Write performance: JDBC batching

```properties
hibernate.jdbc.batch_size=50
hibernate.order_inserts=true
hibernate.order_updates=true
hibernate.jdbc.batch_versioned_data=true
# Postgres: rewrite batches into multi-row inserts at the driver level
# jdbc:postgresql://...?reWriteBatchedInserts=true
# MySQL: rewriteBatchedStatements=true
```

Batch inserts are disabled when ids use **`IDENTITY`**. Use `SEQUENCE` with `allocationSize ≥ batch_size`.

### Batch loop pattern

```java
@Transactional
public void importOrders(List<OrderDto> dtos) {
    for (int i = 0; i < dtos.size(); i++) {
        em.persist(toEntity(dtos.get(i)));
        if (i > 0 && i % 50 == 0) {
            em.flush();   // send the batch
            em.clear();   // release the persistence context memory
        }
    }
}
```

For very large loads:
- Split into **chunks, each in its own transaction** (Spring Batch, Jakarta Batch). This bounds undo/redo and lock time and makes the job restartable.
- Hibernate `StatelessSession`: no persistence context, no dirty checking, no cascades. It is close to raw JDBC.
- Or bypass the ORM: `JdbcTemplate.batchUpdate`, `COPY` (Postgres), or the DB's bulk loader.

## 5.2 Read performance checklist

| Issue | Symptom | Fix |
|-------|---------|-----|
| N+1 | Many identical SELECTs | Fetch join, entity graph, `default_batch_fetch_size` |
| EAGER to-one | Extra SELECTs and joins everywhere | Make it LAZY |
| Loading entities for display | High memory and CPU on dirty-check snapshots | DTO projections, read-only transactions |
| Cartesian product | Row explosion when fetching 2+ collections | Separate queries per collection |
| Pagination over a fetch join | Paging in memory (HHH90003004) | Two-step: page the ids, then fetch |
| Deep OFFSET | Slower pages over time | Keyset pagination |
| Missing indexes | Seq scans in the plan | Index FKs (JPA does **not** create FK indexes), filter and sort columns |
| `IN` clause with many parameters | Plan cache churn | `hibernate.query.in_clause_parameter_padding=true` |
| Hibernate query plan cache misses | High CPU on query compile | Use parameters, never literals |

## 5.3 Open Session in View (OSIV): disable it

Spring Boot enables `spring.jpa.open-in-view=true` by default and logs a warning.

| What OSIV does | Why it hurts |
|----------------|--------------|
| Keeps the EM (and a **DB connection**) open for the whole HTTP request, view rendering included | Connections stay held during JSON serialization and slow clients, so the pool runs out under load |
| Lets lazy loading happen in controllers and serializers | Hides N+1 queries, and those queries run **outside** a transaction (auto-commit) |

```properties
spring.jpa.open-in-view=false
```

Then load exactly what each use case needs in the service layer and return DTOs.

## 5.4 Connection pool sizing

- Hikari is the Spring Boot default. Pool size is **not** "number of threads". Start near `cores * 2 + effective_spindles` (HikariCP guidance) and measure.
- Pool size must satisfy: `sum over all instances ≤ DB max_connections` (minus admin headroom). In Kubernetes with autoscaling this is easy to exceed. Consider **PgBouncer** or RDS Proxy.
- A thread that holds a connection while it waits on a remote call **multiplies** the pool demand. Never call HTTP or messaging inside a transaction.
- Monitor: active, idle and pending connections, and acquisition time (Micrometer `hikaricp_*`).
- With **virtual threads** (Java 21), threads are no longer the limit; the pool is. Bound concurrency with the pool or a semaphore, not with thread counts.
- Set `leakDetectionThreshold` in non-production environments.

## 5.5 Transaction scope and length

```
❌ @Transactional
   public void placeOrder(...) {
       Order o = repo.save(...);
       paymentClient.charge(...);      // remote call holds the DB connection and locks
       kafka.send(...);                // message sent even if the commit later fails
   }

✅ placeOrder():   tx { save order + insert outbox row }        (short, local)
   relay:          read outbox → publish → mark sent            (separate)
   payment:        reacts to the event → its own tx → event back
```

See [08-distributed-transactions.md](08-distributed-transactions.md).

## 5.6 Anti-pattern catalog

| Anti-pattern | Consequence | Correct approach |
|--------------|-------------|------------------|
| `FetchType.EAGER` everywhere | N+1 and huge graphs on every load | LAZY + fetch per use case |
| Returning entities from REST controllers | Lazy-init errors, infinite recursion, schema leaks, over-fetching | DTOs / records |
| OSIV enabled | Pool exhaustion, hidden queries | Disable it |
| `repository.save()` on managed entities | A redundant `merge` copy | Dirty checking |
| `findAll()` then filtering in Java | Loads whole tables | Query with predicates and pagination |
| `CascadeType.ALL` on `@ManyToOne` | Deleting a child deletes the parent | Cascade only parent → child |
| `EnumType.ORDINAL` | Data corruption when the enum changes | `STRING` |
| Lombok `@Data` / `@ToString` on entities | Lazy loads, stack overflow, broken hashCode | Hand-written `equals/hashCode`, exclude associations |
| Huge `@OneToMany` collections | Memory, slow flush | Query with pagination |
| `ddl-auto=update` in production | Uncontrolled schema drift, no rollback | Flyway/Liquibase |
| Catching `OptimisticLockException` inside the transaction | The transaction is already marked rollback-only | Retry outside the transaction boundary |
| Using one EM across threads | Corrupt state | One EM per thread or transaction |
| `@Transactional` on private or self-invoked methods | No transaction at all | See [07](07-declarative-transactions.md) |
| JPA for heavy reporting / analytics | Slow, memory-hungry | Native SQL, jOOQ, views, a read model or warehouse |

## 5.7 Observability

- `hibernate.generate_statistics=true` (non-prod, or sampled): query counts, entity loads, flushes, cache hit ratios.
- `org.hibernate.SQL=DEBUG` + `org.hibernate.orm.jdbc.bind=TRACE` (Hibernate 6) for SQL and bind values. Use them in dev only, because they log PII.
- Slow query log: Hibernate `hibernate.log_slow_query=500` (ms), plus the database's own slow log or `pg_stat_statements`.
- Tracing: OpenTelemetry JDBC instrumentation or `datasource-micrometer` to see SQL spans inside request traces.
- Tests: **Testcontainers** with the real database engine, plus query-count assertions on critical paths.

## 5.8 When not to use JPA

| Need | Better fit |
|------|------------|
| Complex reporting, window functions, CTEs | jOOQ, native SQL, MyBatis |
| Bulk ETL | Spring Batch + JDBC, or DB-native tools |
| Very simple CRUD microservice with high throughput | Spring Data JDBC, JdbcClient |
| Fully reactive stack | R2DBC (Spring Data R2DBC) or Hibernate Reactive. Blocking JPA does not fit a reactive pipeline. |
| Document or graph data | A NoSQL store |

JPA works well for **transactional domain models with rich object graphs and aggregates**. Mixing JPA for commands with SQL or jOOQ for queries is a common, healthy architecture.
