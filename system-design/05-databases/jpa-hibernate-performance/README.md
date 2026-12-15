# JPA / Hibernate Performance

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

JPA (Jakarta Persistence) maps objects to tables; Hibernate is the implementation behind Spring Data JPA. It hides SQL, which is why its performance problems are invisible until production: the code looks like method calls, but each one may be a database round trip.

The costs that matter:

| Cost | Where it comes from |
|---|---|
| **Round trips** | Each statement waits a network hop (0.2–1 ms in a datacenter, more across zones). N+1 multiplies them. |
| **Rows and columns fetched** | Loading whole entities and graphs you don't use; Cartesian products from fetching two collections |
| **Persistence context work** | Every managed entity is snapshotted and dirty-checked at flush; 100,000 managed entities is a memory and CPU problem |
| **Connections** | A connection is held for the whole transaction; the pool is the concurrency limit of the data tier |

### Fetching vocabulary

- **Lazy vs eager:** `@OneToMany` and `@ManyToMany` default to LAZY; `@ManyToOne` and `@OneToOne` default to **EAGER**. Make everything LAZY and choose the fetch per use case.
- **Fetch plan per query:** `JOIN FETCH` in JPQL, an `EntityGraph` (`@EntityGraph` on a Spring Data method), or batch fetching (`@BatchSize`, `hibernate.default_batch_fetch_size`).
- **Projections:** `select new Dto(...)`, Spring Data interface/record projections, or native SQL for read models. No dirty checking, only the columns you need.

## 2. Why It Matters for an Architect

- **N+1 is the most common ORM performance bug.** It passes tests with 5 rows and takes seconds with 5,000.
- **Open Session in View** (enabled by default in Spring Boot: `spring.jpa.open-in-view=true`) lets lazy loading happen while rendering the response, holding a connection for the whole request and hiding N+1 in the web layer. Turn it off.
- **The connection pool is a shared, finite resource.** Its size times the number of instances must stay below the database's connection limit; it caps how many requests can touch the database at once.
- **ORM vs SQL is a per-use-case decision:** JPA for aggregate-oriented writes and simple reads; projections, jOOQ or `JdbcClient` for reporting and bulk work.

## 3. Scenario: N+1 and Its Fixes

[`Library`](src/main/java/com/sysdesign/jpa/Library.java) bootstraps Hibernate 7 with HikariCP and H2, and [`RoundTripCounter`](src/main/java/com/sysdesign/jpa/RoundTripCounter.java) counts every statement execution. The task is to load 100 authors and their 5 books each:

| Strategy | Round trips | Notes |
|---|---|---|
| Lazy loop | **101** | 1 for the authors + 1 per `author.getBooks()` |
| Lazy loop + `default_batch_fetch_size=25` | 5 | Hibernate loads 25 collections per `IN` query; a global safety net |
| `JOIN FETCH` | 1 | Authors and books in one result set |
| Entity graph | 1 | Same SQL, chosen at call time (`@EntityGraph(attributePaths = "books")`) |
| DTO projection | 1 | `select new AuthorBookCount(a.name, count(b)) ...`: counts without loading books |

[`JpaPerformanceTest`](src/test/java/com/sysdesign/jpa/JpaPerformanceTest.java) asserts the 101 and the 1s. Count statements in tests (Hypersistence Utils `SQLStatementCountValidator`, datasource-proxy) so an N+1 regression fails the build.

Fetch-join caveats:

- **Two collection fetches** in one query create a Cartesian product (authors × books × awards) and, for `List`s, `MultipleBagFetchException`. Fetch one collection per query, and use batch fetching for the rest.
- **Pagination with a collection fetch** (`setMaxResults` + `JOIN FETCH` on a collection) makes Hibernate paginate **in memory** after loading everything (warning HHH90003004). Paginate ids first, then fetch the page's graph by `id IN (...)`.

## 4. Scenario: Batch Inserts

Insert 1,000 books:

| Setting | Round trips |
|---|---|
| `hibernate.jdbc.batch_size=0` | one `INSERT` per row, plus sequence calls: over 1,000 |
| `hibernate.jdbc.batch_size=50` | about 20 batches + about 20 sequence calls |

What batching requires:

- **`SEQUENCE` ids with a pooled optimizer** (`allocationSize = 50`): one sequence call per 50 ids. **`IDENTITY` disables insert batching**, because Hibernate must execute each insert to learn its id.
- `hibernate.order_inserts=true` / `order_updates=true` so statements for the same table are grouped.
- **`flush()` and `clear()` every batch** so the persistence context doesn't grow to every row ([`insertBooks`](src/main/java/com/sysdesign/jpa/Library.java)).
- For PostgreSQL also `reWriteBatchedInserts=true` on the JDBC URL; for MySQL `rewriteBatchedStatements=true`.
- For really large loads skip the ORM: `COPY` (PostgreSQL), `LOAD DATA`, or JDBC batches via `JdbcTemplate.batchUpdate`.

Bulk updates and deletes: `UPDATE Book b SET ... WHERE ...` in JPQL (or Spring Data `@Modifying @Query`) is one statement, instead of loading and changing N entities. It bypasses the persistence context, so clear it afterwards.

## 5. Scenario: Connection Pool Exhaustion and Sizing

[`PoolExhaustion`](src/main/java/com/sysdesign/jpa/PoolExhaustion.java) holds both connections of a 2-connection HikariCP pool. The third caller waits `connectionTimeout` (250 ms here; 30 s by default) and gets `SQLTransientConnectionException`. In production this looks like latency climbing to the timeout, then errors, usually caused by slow queries, long transactions, or remote calls inside `@Transactional`.

Sizing:

- **Little's law:** connections in use = queries per second × time each holds a connection. 800 queries/s × 5 ms × 1.5 headroom = **6 connections**.
- HikariCP's guideline for the database side: `connections ≈ (cores × 2) + effective spindles`. A pool of 10–20 per database usually beats 100. More connections than the database has cores mostly adds contention.
- **Total across instances:** 30 pods × 20 = 600 connections, more than PostgreSQL handles well. Put PgBouncer (transaction pooling) or RDS Proxy in front, or shrink per-pod pools.
- With virtual threads, the pool becomes *the* concurrency limit: thousands of virtual threads queue on 20 connections. That's fine as long as the timeout and queue are monitored.

Key HikariCP settings: `maximumPoolSize`, `minimumIdle` (= max for a fixed pool), `connectionTimeout`, `maxLifetime` (shorter than the database/proxy idle kill), `leakDetectionThreshold` (logs connections held too long).

## 6. Other Settings That Matter

| Setting | Why |
|---|---|
| `spring.jpa.open-in-view=false` | No lazy loading in controllers; connections held only for transactions |
| `@Transactional(readOnly = true)` | Hibernate skips dirty checking and snapshots; enables replica routing |
| `hibernate.query.in_clause_parameter_padding=true` | `IN` lists padded to powers of 2: fewer distinct statements, better plan cache |
| `hibernate.query.plan_cache_max_size` | Avoid recompiling JPQL; watch for queries built by string concatenation |
| Second-level cache (Ehcache/Caffeine via JCache) | For read-mostly reference data only; invalidation is per entity region |
| `hibernate.connection.provider_disables_autocommit=true` + Hikari `autoCommit=false` | Skips a `setAutoCommit` round trip per transaction |
| `spring.jpa.properties.hibernate.generate_statistics` (dev only) | Query counts and timings per session |

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Fetch | `JOIN FETCH`: one query, wide rows, one collection at a time | Batch fetching: a few queries, works for many collections |
| Read model | Entities: managed, updatable, heavier | Projections: light and fast, read-only |
| Id generation | `IDENTITY`: simple, no batching | `SEQUENCE` pooled: batching, gaps in ids |
| Pool size | Small: queueing in the app, healthy database | Large: less app queueing, database contention and memory |
| Tooling | JPA everywhere: one model | JPA for writes + SQL (jOOQ/`JdbcClient`) for reads: best tool per job, two styles |

## 8. Anti-patterns

- **EAGER associations** "to avoid lazy exceptions".
- **Open Session in View** left on.
- **`findAll()` and filtering in Java.**
- **Returning entities from REST controllers** (lazy loading during JSON serialization, accidental N+1, leaking internals).
- **`IDENTITY` ids on tables you bulk-insert into.**
- **Loading entities to update one column** in bulk.
- **Fetching two collections in one query.**
- **Pool sized at 100 "to be safe".**
- **`@Transactional` methods that call HTTP services.**

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Detect N+1 in tests | Hypersistence Utils (`SQLStatementCountValidator`), datasource-proxy, Spring Boot `@DataJpaTest` + statement counting |
| See SQL | `logging.level.org.hibernate.SQL=debug`, p6spy, datasource-proxy with query timings |
| Fetch plans | `JOIN FETCH`, `@EntityGraph`, `@BatchSize`, `@Fetch(FetchMode.SUBSELECT)` |
| Projections | Spring Data interface/record/DTO projections, `@Query("select new ...")` |
| Pool | HikariCP (Spring Boot default); Micrometer `hikaricp.connections.*` metrics |
| Server-side pooling | PgBouncer, RDS Proxy, ProxySQL (MySQL) |
| Alternatives | Spring Data JDBC (no lazy loading, aggregate-oriented), jOOQ, `JdbcClient` |

## 10. Design Checklist

- [ ] All associations LAZY; fetch plan defined per use case
- [ ] `open-in-view` disabled
- [ ] Statement counts asserted in repository/service tests for key use cases
- [ ] `default_batch_fetch_size` set as a safety net
- [ ] SEQUENCE ids + `jdbc.batch_size` + `order_inserts` for write-heavy entities
- [ ] Read-only queries use projections and `readOnly = true`
- [ ] Pool size derived from Little's law and the database's connection limit across all instances
- [ ] Hikari metrics and leak detection monitored

## 11. Code Examples

| Class | Scenario |
|---|---|
| [`Author`](src/main/java/com/sysdesign/jpa/Author.java), [`Book`](src/main/java/com/sysdesign/jpa/Book.java) | Entities with pooled SEQUENCE ids and LAZY associations |
| [`Library`](src/main/java/com/sysdesign/jpa/Library.java) | Hibernate 7 bootstrap with `PersistenceConfiguration` + HikariCP; N+1, `JOIN FETCH`, entity graph, projection, batch insert |
| [`RoundTripCounter`](src/main/java/com/sysdesign/jpa/RoundTripCounter.java) | JDBC proxy counting statement executions |
| [`AuthorBookCount`](src/main/java/com/sysdesign/jpa/AuthorBookCount.java) | Record used as a DTO projection |
| [`PoolExhaustion`](src/main/java/com/sysdesign/jpa/PoolExhaustion.java) | Hikari `connectionTimeout` on an exhausted pool; Little's law sizing |
| [`JpaPerformanceDemo`](src/main/java/com/sysdesign/jpa/JpaPerformanceDemo.java) | Prints round trips for each strategy |

### Run it

From `05-databases/` (needs Hibernate, HikariCP and H2 in the local Maven repository or network access):

```bash
mvn test -pl jpa-hibernate-performance
mvn dependency:copy-dependencies -DincludeScope=runtime -pl jpa-hibernate-performance
java -cp "jpa-hibernate-performance/target/classes:jpa-hibernate-performance/target/dependency/*" com.sysdesign.jpa.JpaPerformanceDemo
```

On Windows use `;` instead of `:` in the classpath.

---

## 12. Interview Questions

1. **What is the N+1 problem and how do you fix it?**
   One query loads N parents, then touching a lazy association runs one query per parent. Fix with `JOIN FETCH`, an entity graph, batch fetching, or a projection; detect it with statement-count assertions.

2. **Why is `@ManyToOne` EAGER a problem?**
   Every load of the child loads the parent, often with extra queries (N+1 in reverse), even when nobody needs it. Make it LAZY and fetch explicitly.

3. **Why doesn't Hibernate batch my inserts?**
   `IDENTITY` id generation, `jdbc.batch_size` not set, or statements for different tables interleaved without `order_inserts`.

4. **What is Open Session in View and why disable it?**
   It keeps the persistence context (and a connection) open for the whole web request so lazy loading works in the view. It hides N+1 and holds connections during rendering and serialization.

5. **How do you paginate entities with a collection?**
   Page the parent ids first, then fetch those parents with their collection by `id IN (...)`. Don't combine `JOIN FETCH` on a collection with `setMaxResults`.

6. **How big should the connection pool be?**
   Use Little's law (throughput × hold time) with headroom, keep it small relative to database cores, and make sure pool size × instances fits the database limit; add PgBouncer/RDS Proxy at scale.

7. **When would you not use JPA?**
   Reporting and analytical queries, bulk loads, complex SQL (window functions, CTEs), and read models where projections or jOOQ are clearer and faster.

8. **What does the persistence context cost?**
   Memory for each managed entity plus a snapshot, and dirty checking of all of them at flush. Long batch jobs must flush and clear; read-only transactions can skip snapshots.

9. **What's the second-level cache good for?**
   Read-mostly reference entities shared across sessions. It's not a general cache: invalidation is per region, and in a cluster it needs a distributed provider.

---

## 13. References

- Vlad Mihalcea, *High-Performance Java Persistence*, and vladmihalcea.com articles on N+1, batching and OSIV
- Hibernate ORM 7 *User Guide*: *Fetching*, *Batching*, *Statistics*
- Jakarta Persistence 3.2 specification (`PersistenceConfiguration`)
- HikariCP wiki, *About Pool Sizing*
- Spring Data JPA reference, *Projections* and *Entity Graphs*
- Thorben Janssen, *Hibernate Tips*
