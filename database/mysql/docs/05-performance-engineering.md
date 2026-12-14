# Level 5 – Performance Engineering

Topics 49–62. Goal: find the slow thing with evidence, fix it at the right layer, and prove the fix with measurement.

---

## 49. Query optimization

**Method (in this order):**
1. **Find**: the slow query log, Performance Schema digests, or APM (topic 51, 60).
2. **Measure**: `EXPLAIN ANALYZE` to get actual rows and time (topic 50).
3. **Fix the cheapest layer first:**
   - Does the query need to run at all? Cache it, batch it, remove an N+1 (topic 55).
   - Is it fetching too much? Name the columns, add `LIMIT`, use keyset pagination (topic 57).
   - Can it use an index? Make it sargable and add a composite or covering index (topics 31–33).
   - Is the shape right? Rewrite correlated subqueries, pre-aggregate before joins.
   - Is the schema right? Denormalize or add a summary table (topic 8).
   - Is the server right? Buffer pool, I/O, config.
   - Is one box enough? Replicas or sharding (Level 6).
4. **Verify** with the same measurement, under realistic data volume.

**Rewrites that pay off:**

```sql
-- OR across different columns → UNION ALL (each branch can use its own index)
SELECT * FROM customer WHERE email = ? OR phone = ?;
SELECT * FROM customer WHERE email = ?
UNION ALL
SELECT * FROM customer WHERE phone = ? AND email <> ?;

-- Aggregate first, then join (shrinks the join input)
SELECT c.email, t.cnt FROM customer c
JOIN (SELECT customer_id, COUNT(*) cnt FROM orders GROUP BY customer_id) t ON t.customer_id = c.id;

-- Existence check: EXISTS / LIMIT 1, not COUNT(*)
SELECT EXISTS(SELECT 1 FROM orders WHERE customer_id = ? AND status = 'NEW');
```

Optimizer hints (last resort; prefer fixing statistics and indexes):
```sql
SELECT /*+ INDEX(o idx_orders_customer_created) JOIN_ORDER(c, o) MAX_EXECUTION_TIME(2000) */ ...
```

---

## 50. EXPLAIN and EXPLAIN ANALYZE

```sql
EXPLAIN SELECT o.id, o.total FROM orders o JOIN customer c ON c.id = o.customer_id
WHERE c.country = 'IN' AND o.created_at >= '2026-01-01';

EXPLAIN FORMAT=TREE  ...;     -- iterator tree (readable)
EXPLAIN FORMAT=JSON  ...;     -- costs, used columns
EXPLAIN ANALYZE      ...;     -- EXECUTES the query: actual time, rows, loops per iterator
```

**Classic EXPLAIN columns:**

| Column | What to look for |
|---|---|
| `type` | From best to worst: `system` > `const` > `eq_ref` > `ref` > `range` > `index` (full index scan) > **`ALL`** (full table scan) |
| `possible_keys` / `key` | Candidate indexes vs the one actually chosen |
| `key_len` | How many bytes (so how many columns) of a composite index are used |
| `ref` | What is compared to the index (`const`, a column) |
| `rows` × `filtered` | Estimated rows examined and the % that survive the filter |
| `Extra` | `Using index` ✅ covering · `Using index condition` (ICP) · `Using where` · **`Using filesort`** ⚠ · **`Using temporary`** ⚠ · `Using join buffer (hash join)` |

**EXPLAIN ANALYZE output:**
```
-> Nested loop inner join  (cost=12.5 rows=40) (actual time=0.08..0.9 rows=37 loops=1)
    -> Index range scan on o using idx_orders_created (actual time=0.05..0.3 rows=120 loops=1)
    -> Filter: (c.country = 'IN')  (actual time=0.004..0.004 rows=0.3 loops=120)
        -> Single-row index lookup on c using PRIMARY (id=o.customer_id) (... loops=120)
```
Read it inside-out. Compare **estimated rows vs actual rows**: a big gap means stale statistics (run `ANALYZE TABLE`, or add a histogram). `actual time` is per loop, so multiply by `loops`.

**Pitfall.** `EXPLAIN ANALYZE` really runs the query, and that includes multi-table `UPDATE`/`DELETE`. Run it on a copy of the data, or inside a transaction you roll back.

---

## 51. Slow query log

```ini
slow_query_log = ON
slow_query_log_file = /var/log/mysql/slow.log
long_query_time = 0.5                   # seconds (supports microseconds)
log_queries_not_using_indexes = ON      # noisy; use with throttle
log_throttle_queries_not_using_indexes = 60
min_examined_row_limit = 1000
log_slow_extra = ON                     # 8.0.14+: bytes sent, sort/tmp stats, etc.
```

```sql
SET PERSIST slow_query_log = ON, long_query_time = 0.5;
```

Analyse by **query fingerprint** (normalized pattern), not by individual statements:
```bash
mysqldumpslow -s t -t 10 /var/log/mysql/slow.log          # bundled, basic
pt-query-digest /var/log/mysql/slow.log > digest.txt       # Percona Toolkit: ranks by total time
```

Prioritize by **total time = count × average**. A 5 ms query run 2 million times a day matters more than one 30 s report.

Tip: temporarily set `long_query_time=0` on a replica, or for a short window, to capture the full workload for analysis. Watch the disk usage while you do.

---

## 52. Index optimization

**Process:**
1. Collect the top query patterns (digests).
2. For each, design the ideal composite index (ERS: Equality, Range, Sort, then covering columns).
3. Merge candidate indexes that share a prefix: `(a)` is redundant if `(a,b)` exists.
4. Drop unused and duplicate indexes. Make them **invisible first**, watch for a week, then drop.

```sql
SELECT * FROM sys.schema_unused_indexes WHERE object_schema = 'shop';
SELECT * FROM sys.schema_redundant_indexes WHERE table_schema = 'shop';
SELECT * FROM sys.schema_tables_with_full_table_scans WHERE object_schema = 'shop';
SELECT * FROM sys.statements_with_full_table_scans LIMIT 10;

ALTER TABLE orders ALTER INDEX idx_old INVISIBLE;     -- the optimizer ignores it; still maintained
ALTER TABLE orders DROP INDEX idx_old;

-- Online index build (in-place, concurrent DML allowed)
ALTER TABLE orders ADD INDEX idx_status_created (status, created_at), ALGORITHM=INPLACE, LOCK=NONE;
```

**Anti-patterns:** an index on every column; indexes on low-selectivity columns alone; duplicate PK columns appended to secondary indexes (the PK is already included); more than about 6–8 indexes on a write-heavy table; very long `VARCHAR` keys (use a prefix or a hash column).

---

## 53. Query execution plans

How the optimizer builds a plan:
1. **Transformations**: subqueries → semi-joins, derived-table merging, constant propagation, outer → inner join when the WHERE rejects NULLs.
2. **Access paths per table**: const or ref lookup, range, index scan, full scan, index merge, skip scan.
3. **Join order**: greedy or exhaustive search, limited by `optimizer_search_depth`. The smaller (filtered) table goes first in nested loops.
4. **Join algorithm**: nested-loop with index lookups; **hash join** when there is no index (8.0.18+); BKA/MRR.
5. **Sort/group strategy**: use index order, or filesort, or a temp table.

**Plan stability tools:**
- Persistent statistics: `innodb_stats_persistent=ON` (the default), sampled pages tuned with `STATS_SAMPLE_PAGES`.
- Histograms for skewed, non-indexed columns.
- Optimizer hints, and as a last resort `optimizer_switch` flags.
- **Query rewrite plugin**: rewrites a bad ORM query on the server without an app deploy (for emergencies).

**Plan regressions** after an upgrade or a data change are common. Capture plans for critical queries in CI (`EXPLAIN FORMAT=JSON`) and diff them.

---

## 54. Full table scans

`type: ALL` (or `index`, a full index scan) in EXPLAIN.

**When a full scan is fine:** small tables (under a few thousand rows), or a query that needs a large fraction of the table (a report over 40% of rows), where sequential I/O beats random lookups.

**Common accidental causes:**

| Cause | Example | Fix |
|---|---|---|
| Function on the column | `DATE(created_at) = ?` | Range predicate, or a functional index |
| Implicit type conversion | `WHERE phone = 12345` (phone is VARCHAR) | Pass a string; in JDBC use `setString` |
| Collation/charset mismatch in a join | utf8mb3 vs utf8mb4 columns | Align charset and collation |
| Leading wildcard | `LIKE '%abc'` | FULLTEXT or a search engine |
| OR across columns | `a=? OR b=?` | UNION ALL, or index merge |
| Missing composite index | `WHERE x=? ORDER BY y LIMIT 10` | `(x,y)` |
| `NOT IN`, `<>` on large ranges | | Restructure; these rarely benefit from an index |

Detect them in production: the `Select_scan` and `Handler_read_rnd_next` status counters, and `sys.statements_with_full_table_scans`.

---

## 55. N+1 query problem

**Concept.** One query loads N parents, then **one query per parent** loads its children: 1 + N round trips. It is the most common ORM performance bug.

```java
List<Order> orders = orderRepo.findByStatus("NEW");    // 1 query
for (Order o : orders) {
    o.getItems().size();                                // +1 query per order (lazy load)
}
```

**Detect:** Hibernate statistics (`spring.jpa.properties.hibernate.generate_statistics=true`), SQL logging (`logging.level.org.hibernate.SQL=debug`), assertions in tests with `datasource-proxy` or Hypersistence `SQLStatementCountValidator`, or the Performance Schema digest showing the same query with a huge count.

**Fixes:**
```java
// 1. Fetch join
@Query("select distinct o from Order o join fetch o.items where o.status = :s")
List<Order> findWithItems(@Param("s") String s);

// 2. Entity graph
@EntityGraph(attributePaths = {"items", "customer"})
List<Order> findByStatus(String status);

// 3. Batch fetching: N queries become N / batchSize queries using IN (...)
spring.jpa.properties.hibernate.default_batch_fetch_size=50

// 4. DTO projection: fetch exactly what the API needs, in one query
@Query("select new com.shop.OrderSummary(o.id, o.total, c.email) from Order o join o.customer c")
```

**Pitfall.** Fetch-joining **two collections** gives a Cartesian product (or Hibernate's `MultipleBagFetchException`). Fetch one collection per query, and use batch fetching for the rest.

---

## 56. Connection pooling

**Why.** Opening a MySQL connection costs a TCP + TLS handshake, authentication and a server thread: milliseconds and server memory. A pool reuses a fixed set of open connections.

**Sizing.** More connections ≠ more throughput. Past the number of cores plus disks, the DB spends time context-switching and contending on locks.
- A starting formula (from the HikariCP wiki): `connections ≈ (cores × 2) + effective_spindles`. Typically **10–30 per app instance**.
- **Global budget**: `app_instances × pool_size` (+ admin, batch, migration headroom) must stay below `max_connections`. With 50 pods × 20 connections = 1000, that is likely already too many. Consider ProxySQL or MySQL Router for multiplexing, or smaller pools.

**What the pool must handle:** a validation or keepalive query, a max lifetime **shorter than** the server or load balancer `wait_timeout`, leak detection, and fast failure when the pool is exhausted (`connectionTimeout`).

**Pitfalls:**
- Session state leaks between borrowers: temp tables, `SET` variables, an open transaction.
- Pool exhaustion caused by a slow downstream call inside `@Transactional`.
- Holding a connection while streaming a large result to a slow client.

Java configuration is in topic 99 (HikariCP).

---

## 57. Pagination: offset vs keyset pagination

**OFFSET pagination**
```sql
SELECT id, created_at, total FROM orders
WHERE customer_id = 7 ORDER BY created_at DESC, id DESC
LIMIT 20 OFFSET 100000;
```
MySQL reads and **discards** 100,020 rows: O(offset). Rows also shift when data changes, giving duplicates or skipped rows between pages.

**Keyset (seek / cursor) pagination**
```sql
-- first page
SELECT id, created_at, total FROM orders
WHERE customer_id = 7
ORDER BY created_at DESC, id DESC LIMIT 20;

-- next page: pass the last row's (created_at, id) as the cursor
SELECT id, created_at, total FROM orders
WHERE customer_id = 7
  AND (created_at < '2026-11-02 10:15:00'
       OR (created_at = '2026-11-02 10:15:00' AND id < 98231))
ORDER BY created_at DESC, id DESC LIMIT 20;
-- index: (customer_id, created_at, id)
```
⚠ **Use the expanded OR form, not a row constructor.** MySQL does not turn `(created_at, id) < (?, ?)` into an index range: it reads the index from the start and filters, so deep pages are as slow as OFFSET. Lab 05 (exercise 5.5) measures this: 150,020 index entries read vs 21.

| | Offset | Keyset |
|---|---|---|
| Deep page cost | O(offset) | O(page size) |
| Jump to page N | ✅ | ❌ (next and previous only) |
| Stable under inserts | ❌ | ✅ |
| Total count | Needs `COUNT(*)` (expensive) | Usually skipped ("load more") |
| API shape | `?page=5&size=20` | `?after=<opaque cursor>&size=20` |

Spring Data: `Pageable` is offset-based. For keyset use `Window<T>` with `ScrollPosition.keyset()` (Spring Data 3.1+), or a custom query. Return `Slice` instead of `Page` to avoid the count query.

---

## 58. Batch inserts and updates

The cost of 10,000 single-row inserts is dominated by round trips and commits (each commit fsyncs redo and the binlog).

**Techniques, roughly from smallest to largest gain:**
1. **One transaction** around many statements (one fsync instead of 10,000).
2. **Multi-row `INSERT ... VALUES (...),(...),...`** of 500–5,000 rows each.
3. **JDBC batching + `rewriteBatchedStatements=true`**: Connector/J rewrites a batch into multi-row inserts.
4. **`LOAD DATA [LOCAL] INFILE`** for bulk loads, often 10–20× faster than INSERT.

```java
String sql = "INSERT INTO product (sku, name, price, stock) VALUES (?,?,?,?)";
try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
    c.setAutoCommit(false);
    int n = 0;
    for (Product p : products) {
        ps.setString(1, p.sku()); ps.setString(2, p.name());
        ps.setBigDecimal(3, p.price()); ps.setInt(4, p.stock());
        ps.addBatch();
        if (++n % 1000 == 0) { ps.executeBatch(); c.commit(); }   // chunked commits
    }
    ps.executeBatch(); c.commit();
}
// JDBC URL: jdbc:mysql://host/shop?rewriteBatchedStatements=true
```

Hibernate batching:
```properties
spring.jpa.properties.hibernate.jdbc.batch_size=500
spring.jpa.properties.hibernate.order_inserts=true
spring.jpa.properties.hibernate.order_updates=true
```
⚠ Hibernate **cannot batch inserts for `GenerationType.IDENTITY`** (AUTO_INCREMENT), because it needs each generated id immediately. Options: use JDBC or `JdbcTemplate.batchUpdate` for bulk paths, or app-generated ids (UUIDv7, or a TABLE/sequence emulation with pooled ids).

**Large updates and deletes:** process in **chunks** by PK range to limit lock time, undo size and replica lag:
```sql
-- repeat until 0 rows affected
DELETE FROM audit_log WHERE created_at < '2025-01-01' ORDER BY id LIMIT 5000;
```

---

## 59. Database caching

| Layer | What | Notes |
|---|---|---|
| InnoDB buffer pool | Pages | Automatic; size it right (topic 26) |
| ~~Query cache~~ | — | Removed in 8.0 (it was a global mutex bottleneck) |
| Hibernate L1 (persistence context) | Entities per transaction | Automatic, per session |
| Hibernate L2 / query cache | Entities across sessions | Ehcache, Caffeine, Infinispan; good for read-mostly reference data |
| Application cache | Results / DTOs | Spring `@Cacheable` + Caffeine (local) or Redis (shared) |
| Proxy cache | Query results | ProxySQL query rules with TTL |
| HTTP / CDN | API responses | ETag, Cache-Control |

**Patterns:**
- **Cache-aside** (most common): read from the cache; on a miss, load from the DB and populate the cache; on a write, update the DB, then **evict** the cache key.
- **Write-through / write-behind**: the cache writes to the DB (more complex).
- **CDC-driven invalidation**: Debezium binlog events evict or refresh cache keys. This is reliable even when writes bypass the app.

```java
@Cacheable(cacheNames = "product", key = "#id")
public ProductDto get(long id) { ... }

@CacheEvict(cacheNames = "product", key = "#cmd.id")
@Transactional
public void update(UpdateProduct cmd) { ... }
```

**Pitfalls:** stale data (set TTLs and decide on an acceptable staleness per use case); cache stampede when a hot key expires (use request coalescing, early refresh, or jitter); evicting before commit, so a concurrent reader re-caches the old value (evict **after commit**: `@TransactionalEventListener(phase = AFTER_COMMIT)`).

---

## 60. MySQL Performance Schema

**Concept.** Low-overhead, in-memory instrumentation of server internals: statements, stages, waits, locks, memory, connections, errors and replication. It is on by default.

```sql
-- Top queries by total latency (statement digests = normalized fingerprints)
SELECT digest_text, count_star,
       ROUND(sum_timer_wait/1e12, 2)  AS total_s,
       ROUND(avg_timer_wait/1e9, 2)   AS avg_ms,
       sum_rows_examined, sum_rows_sent, sum_no_index_used
FROM performance_schema.events_statements_summary_by_digest
ORDER BY sum_timer_wait DESC LIMIT 10;

-- Rows examined vs rows sent ratio → missing index indicator
-- Current waits / locks
SELECT * FROM performance_schema.data_lock_waits;
SELECT * FROM performance_schema.events_waits_current WHERE event_name LIKE 'wait/io%';

-- Table I/O hotspots
SELECT object_name, count_read, count_write, sum_timer_wait
FROM performance_schema.table_io_waits_summary_by_table
WHERE object_schema = 'shop' ORDER BY sum_timer_wait DESC;

-- Enable more instrumentation at runtime (with care)
UPDATE performance_schema.setup_consumers SET enabled = 'YES' WHERE name LIKE 'events_statements_history%';
```

Key tables: `events_statements_summary_by_digest`, `table_io_waits_summary_by_index_usage`, `data_locks`, `metadata_locks`, `memory_summary_global_by_event_name`, `replication_*`, `threads`.

Reset counters for a clean measurement window: `CALL sys.ps_truncate_all_tables(FALSE);`

---

## 61. sys schema

**Concept.** Views and procedures on top of Performance Schema and information_schema, with human-readable units. Start every investigation here.

| View | Answers |
|---|---|
| `sys.statement_analysis` | Which queries cost the most total time? |
| `sys.statements_with_full_table_scans` | Which queries scan? |
| `sys.statements_with_temp_tables` / `_with_sorting` | Which queries spill or sort? |
| `sys.schema_unused_indexes` / `schema_redundant_indexes` | Which indexes can be dropped? |
| `sys.schema_index_statistics` | Index usage per table |
| `sys.innodb_lock_waits` | Who blocks whom right now, plus the KILL statement |
| `sys.schema_table_lock_waits` | Metadata-lock waits (stuck ALTERs) |
| `sys.host_summary` / `user_summary` | Load per client host or user |
| `sys.memory_global_by_current_bytes` | Where memory goes |
| `sys.io_global_by_file_by_bytes` | Hot files |
| `sys.innodb_buffer_stats_by_table` | Buffer pool usage per table |
| `sys.processlist` / `sys.session` | Better `SHOW PROCESSLIST` |

```sql
SELECT * FROM sys.statement_analysis LIMIT 10;
SELECT waiting_query, blocking_query, sql_kill_blocking_connection FROM sys.innodb_lock_waits;
CALL sys.diagnostics(60, 30, 'current');    -- 60 s snapshot report for support cases
```

---

## 62. Database benchmarking and load testing

**Principles:**
- Use **production-like data volume and distribution**. 1,000 rows tells you nothing about a 100M-row table.
- **Warm up** the buffer pool before measuring.
- Measure **throughput and latency percentiles** (p95, p99), not averages.
- Change **one variable at a time**, and repeat each run.
- Find the **saturation point**: increase concurrency until latency spikes.
- Watch the system as well: CPU, IOPS, disk latency, buffer pool hit ratio, lock waits, replication lag.

**Tools:**

| Tool | Use |
|---|---|
| **sysbench** | Standard OLTP micro-benchmarks (read-only, read-write, point select) |
| `mysqlslap` | Bundled; quick concurrency tests |
| HammerDB | TPC-C/TPC-H-like workloads |
| JMeter / Gatling / k6 | End-to-end through your Java API (the most realistic) |
| pt-upgrade, ProxySQL mirroring | Replay real queries against a new version or config |

```bash
sysbench oltp_read_write --mysql-host=127.0.0.1 --mysql-user=root --mysql-password=root \
  --mysql-db=sbtest --tables=10 --table-size=1000000 prepare
sysbench oltp_read_write --mysql-host=127.0.0.1 --mysql-user=root --mysql-password=root \
  --mysql-db=sbtest --tables=10 --table-size=1000000 --threads=32 --time=300 \
  --report-interval=10 --percentile=99 run
```

**Architect's view.** Benchmark the **application path** (API → Hikari → MySQL) to find the real bottleneck. It is often pool size, N+1 queries or lock contention, not raw MySQL speed. Use the results for capacity planning: QPS per core, headroom to 70% CPU, and growth projections.
