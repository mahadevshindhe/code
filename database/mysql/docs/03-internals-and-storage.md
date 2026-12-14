# Level 3 – MySQL Internals and Storage

Topics 23–34. Goal: understand what happens inside the server so you can predict performance instead of guessing.

---

## 23. MySQL architecture and query execution lifecycle

```
Client ──► 1. Connection: thread, auth, TLS, session state
           2. Parser: SQL text → parse tree (syntax errors here)
           3. Resolver / Preprocessor: names, privileges, views expanded
           4. Optimizer: query rewrites + cost-based plan
                - subquery → semi-join, constant propagation, outer → inner join
                - join order, access method (index/range/ref/scan), hash join
                - uses statistics (index cardinality, histograms)
           5. Executor: iterator tree pulls rows from the storage engine via the handler API
           6. Storage engine (InnoDB): buffer pool, locks, MVCC, redo/undo
           7. Result rows streamed to client; on COMMIT: redo flush + binlog write (2PC)
```

Key facts:
- **There is no query cache.** It was removed in 8.0. Cache in the application or a proxy (topic 59).
- **Prepared statements**: parsed once per connection, executed many times. Connector/J emulates them on the client unless `useServerPrepStmts=true`.
- **Cost model**: tunable in `mysql.server_cost` and `mysql.engine_cost`. You rarely change it.
- **Write path on commit** (InnoDB + binlog, internal XA):
  1. Prepare in InnoDB (redo written, transaction marked prepared)
  2. Write and fsync the binlog (`sync_binlog=1`)
  3. Commit in InnoDB

  This **two-phase commit** keeps the binlog (replicas, CDC) and the data consistent after a crash.

```sql
EXPLAIN FORMAT=TREE SELECT * FROM orders WHERE customer_id = 7;   -- iterator plan
SET optimizer_trace = 'enabled=on';
SELECT * FROM orders WHERE customer_id = 7;
SELECT * FROM information_schema.optimizer_trace\G                 -- why the optimizer chose this plan
SET optimizer_trace = 'enabled=off';
```

---

## 24. Storage engines: InnoDB vs MyISAM

| Feature | InnoDB (default) | MyISAM (legacy) |
|---|---|---|
| Transactions / ACID | Yes | No |
| Locking | Row-level + MVCC | Table-level |
| Crash recovery | Automatic (redo log) | Manual repair, possible corruption |
| Foreign keys | Yes | No |
| Clustered PK | Yes | No (heap + separate index file) |
| Caching | Data + indexes in buffer pool | Indexes only (key cache); data in OS cache |
| `COUNT(*)` | Scans an index | Instant (stored count) |
| Full-text / spatial | Yes (5.6+ / 5.7+) | Yes |

Other engines: `MEMORY` (volatile; use only for scratch data), `ARCHIVE` (compressed, insert-only), `CSV`, `BLACKHOLE` (a binlog relay trick), `FEDERATED`. **NDB** is a separate distributed engine for MySQL Cluster.

```sql
SELECT table_name, engine FROM information_schema.tables
WHERE table_schema NOT IN ('mysql','sys','performance_schema','information_schema') AND engine <> 'InnoDB';
ALTER TABLE legacy_table ENGINE = InnoDB;     -- migration (rebuilds the table)
```

**Architect's view.** Use InnoDB for everything. MyISAM breaks transactions, replication safety, Group Replication (which requires InnoDB and a PK on every table) and point-in-time recovery.

---

## 25. InnoDB architecture

```
                 IN-MEMORY                                   ON-DISK
 ┌───────────────────────────────────────┐   ┌─────────────────────────────────────────┐
 │ Buffer Pool (pages: data, index, undo)│   │ System tablespace  ibdata1 (change buf) │
 │   ├─ LRU list (young / old sublists)  │   │ File-per-table     shop/orders.ibd      │
 │   ├─ Flush list (dirty pages)         │──►│ General tablespaces  *.ibd (shared)     │
 │   └─ Adaptive Hash Index              │   │ Undo tablespaces   undo_001, undo_002   │
 │ Change Buffer (secondary idx changes) │   │ Temp tablespaces   ibtmp1, #innodb_temp │
 │ Log Buffer ───────────────────────────┼──►│ Redo log          #innodb_redo/#ib_redoN│
 └───────────────────────────────────────┘   │ Doublewrite buffer  #ib_*.dblwr         │
   Background threads: page cleaners,        └─────────────────────────────────────────┘
   purge threads, log writer/flusher, I/O
```

- **Page**: the unit of I/O, 16 KB by default. Rows live in pages; pages form B+trees.
- **Doublewrite buffer**: pages are written here first, so a torn (half-written) page can be repaired after a crash.
- **Change buffer**: delays updates to non-unique secondary index pages that are not in memory, and merges them later. That cuts random I/O.
- **Adaptive hash index (AHI)**: builds hash lookups automatically on hot index pages. It is sometimes disabled under high contention.
- **Purge**: removes delete-marked rows and old undo records once no read view needs them.
- **Crash recovery**: replay redo, then roll back uncommitted transactions using undo.

```sql
SHOW ENGINE INNODB STATUS\G   -- semaphores, transactions, latest deadlock, buffer pool, row ops
```

---

## 26. Buffer Pool

**Concept.** The InnoDB cache for data and index pages. It is the single most important memory setting.

- **Sizing**: on a dedicated DB host, about 50–75% of RAM. Set `innodb_dedicated_server=ON` to let MySQL size the buffer pool and redo log automatically.
- **LRU with midpoint insertion**: new pages go into the "old" sublist (the last 3/8). They are promoted only if they are accessed again after `innodb_old_blocks_time` (1 s). This protects the hot set from one-off full scans.
- **Dirty pages** are flushed by page cleaners according to `innodb_max_dirty_pages_pct` and the adaptive flushing driven by redo usage.
- **Instances**: `innodb_buffer_pool_instances` reduces mutex contention on large pools.
- **Warm restart**: the buffer pool state is dumped at shutdown and loaded at startup (`innodb_buffer_pool_dump_at_shutdown`), so performance does not drop off a cliff after a restart.

```sql
SELECT @@innodb_buffer_pool_size / 1024 / 1024 / 1024 AS gb;
SET PERSIST innodb_buffer_pool_size = 8 * 1024 * 1024 * 1024;   -- online resize

-- hit ratio: should be > 99% for OLTP
SELECT (1 - (SELECT variable_value FROM performance_schema.global_status WHERE variable_name='Innodb_buffer_pool_reads')
          / (SELECT variable_value FROM performance_schema.global_status WHERE variable_name='Innodb_buffer_pool_read_requests')) * 100 AS hit_pct;

-- which tables occupy the pool
SELECT * FROM sys.innodb_buffer_stats_by_table ORDER BY allocated DESC LIMIT 10;
```

**Architect's view.** "Working set fits in the buffer pool" is the line between millisecond and disk-bound latency. When the working set outgrows RAM, choose between a bigger box (vertical scaling), archiving old data, partitioning, or sharding.

---

## 27. Redo logs and Undo logs

| | Redo log | Undo log |
|---|---|---|
| Purpose | **Durability**: replay committed changes after a crash | **Atomicity + MVCC**: roll back, and serve old row versions to readers |
| Content | Physical changes to pages ("page X offset Y = Z") | Logical before-images of rows |
| Write pattern | Sequential append, circular | Stored in undo tablespaces |
| Write-ahead | Changes are logged before the dirty page is flushed (WAL) | |

**Commit durability: `innodb_flush_log_at_trx_commit`**

| Value | Behaviour | Data loss risk |
|---|---|---|
| **1** (default) | Write + fsync redo at each commit | None (full ACID) |
| 2 | Write at commit, fsync about once per second | OS crash: about 1 s |
| 0 | Write + fsync about once per second | mysqld crash: about 1 s |

Redo capacity: `innodb_redo_log_capacity` (8.0.30+, can be resized online). Too small causes checkpoint storms and write stalls; size it for about an hour of peak redo.

Undo: **long-running transactions** stop purge, the "history list length" grows, undo bloats, and every reader slows down as it walks longer version chains.

```sql
SHOW ENGINE INNODB STATUS\G            -- look for "History list length"
SELECT trx_id, trx_started, trx_rows_modified, trx_mysql_thread_id
FROM information_schema.innodb_trx ORDER BY trx_started LIMIT 5;   -- oldest transactions
```

**Java pitfall.** A `@Transactional` method that calls a slow HTTP API keeps a transaction, and its read view, open, which blocks purge for every table.

---

## 28. Binary logs (Binlog)

**Concept.** A server-level log of all changes, independent of the engine. It is used for **replication**, **point-in-time recovery** and **CDC** (Debezium, Maxwell).

| `binlog_format` | Logs | Notes |
|---|---|---|
| **ROW** (default) | Before/after row images | Deterministic, safe; larger volume |
| STATEMENT | SQL text | Small, but unsafe with `NOW()`, `UUID()`, `LIMIT` without `ORDER BY` |
| MIXED | Statement unless unsafe | Legacy |

Key settings:
```ini
log_bin = binlog
binlog_format = ROW
binlog_row_image = FULL          # MINIMAL cuts size but CDC tools usually need FULL
sync_binlog = 1                  # fsync per commit group: durable
binlog_expire_logs_seconds = 604800
gtid_mode = ON
enforce_gtid_consistency = ON
```

```sql
SHOW BINARY LOGS;
SHOW BINLOG EVENTS IN 'binlog.000012' LIMIT 10;
```
```bash
mysqlbinlog --base64-output=DECODE-ROWS -vv binlog.000012 | less
```

**Architect's view.** `innodb_flush_log_at_trx_commit=1` plus `sync_binlog=1` is the "durable" pair. Relax them only on replicas, or on data you can rebuild. The binlog is also your event stream: CDC from the binlog is the cleanest way to feed caches, search indexes and read models.

---

## 29. Tablespaces and data files

| Tablespace | File(s) | Contents |
|---|---|---|
| System | `ibdata1` | Change buffer, doublewrite (older versions), legacy data |
| File-per-table (default) | `schema/table.ibd` | One table's clustered and secondary indexes |
| General | `CREATE TABLESPACE ts ADD DATAFILE 'ts.ibd'` | Many tables in one file |
| Undo | `undo_001`, `undo_002` | Undo logs; can be truncated |
| Temporary | `ibtmp1`, `#innodb_temp/` | User and internal temp tables |
| Data dictionary | `mysql.ibd` | Metadata |

```sql
SELECT name, file_size/1024/1024 AS mb, allocated_size/1024/1024 AS alloc_mb
FROM information_schema.innodb_tablespaces ORDER BY file_size DESC LIMIT 10;

OPTIMIZE TABLE orders;   -- = ALTER TABLE ... FORCE: rebuilds and reclaims free space
ALTER TABLE big_log ROW_FORMAT=COMPRESSED KEY_BLOCK_SIZE=8;   -- page compression
```

Row formats: `DYNAMIC` (default; long values stored off-page), `COMPACT`, `COMPRESSED`, `REDUNDANT`.

**Pitfalls.** Deleting rows does not shrink the `.ibd` file; space is reused internally. A rebuild reclaims it, but needs free disk space equal to the table size. `ibdata1` never shrinks.

---

## 30. Clustered and secondary indexes

**Clustered index = the table.** InnoDB stores rows in a B+tree ordered by the PK. The leaf pages contain the full rows.

**Secondary index** leaves contain `(indexed columns + PK value)`. A lookup goes secondary index → PK → clustered index (the "bookmark lookup", or double dip).

```
 Secondary idx (email)                Clustered idx (id)
 ┌──────────────────┐                 ┌──────────────────────────────┐
 │ a@x.io  → id=42  │ ── PK lookup ─► │ id=42 | a@x.io | Ann | IN | …│
 │ b@x.io  → id=7   │                 │ …                            │
 └──────────────────┘                 └──────────────────────────────┘
```

If there is no PK, InnoDB uses the first `UNIQUE NOT NULL` index. Failing that, it adds a hidden 6-byte `DB_ROW_ID`, which cannot be used for queries and causes problems for replication. **Always define a PK** (`sql_require_primary_key=ON`).

**PK design consequences:**
- A **wide PK** (for example a `VARCHAR(255)` or a random 36-char UUID string) is copied into **every** secondary index.
- A **random PK** (UUIDv4) inserts into random leaf pages, causing page splits, about 50% fill, and buffer pool churn. Use auto-increment, `UUID_TO_BIN(uuid, 1)` or UUIDv7.
- **Range scans by PK** are very fast because rows are physically adjacent. Choosing `(tenant_id, id)` as the PK groups each tenant's data together.

---

## 31. B-Tree indexes

**Concept.** InnoDB indexes are **B+trees**: balanced, with sorted keys, all data in the leaves, and leaves linked to their neighbours for range scans. A tree of height 3–4 covers hundreds of millions of rows, so a point lookup costs about 3–4 page reads (mostly from the buffer pool).

A B-tree index supports:
- Equality: `=`, `IN`, `<=>`
- Ranges: `<`, `>`, `BETWEEN`, `LIKE 'abc%'` (prefix only)
- `ORDER BY` / `GROUP BY` on index order, which avoids a filesort
- `MIN`/`MAX` from the ends of the index

It does not support: `LIKE '%abc'`, functions on the column (unless you build a **functional index**), or a type mismatch with implicit conversion.

```sql
CREATE INDEX idx_customer_country ON customer (country);
CREATE INDEX idx_email_lower ON customer ((LOWER(email)));        -- functional index (8.0.13+)
CREATE INDEX idx_name_prefix ON product (name(20));               -- prefix index
CREATE INDEX idx_orders_created_desc ON orders (created_at DESC); -- descending index (8.0+)
ALTER TABLE customer ALTER INDEX idx_customer_country INVISIBLE;  -- test dropping safely
```

Other index types: `FULLTEXT` (inverted index, `MATCH ... AGAINST`), `SPATIAL` (R-tree), hash (MEMORY engine only; AHI is internal).

**Cost.** Every index slows writes, uses buffer pool memory, and adds options the optimizer must weigh. Find unused and duplicate indexes with `sys.schema_unused_indexes` and `sys.schema_redundant_indexes`.

---

## 32. Composite indexes

**Concept.** An index on `(a, b, c)` is sorted by a, then b, then c. It works like a phone book sorted by (last name, first name).

**Leftmost prefix rule.** An index on `(a,b,c)` serves:

| Query predicate | Uses index? |
|---|---|
| `a = 1` | ✅ |
| `a = 1 AND b = 2` | ✅ |
| `a = 1 AND b = 2 AND c = 3` | ✅ all three columns |
| `b = 2` | ❌ (no leading column; 8.0 *skip scan* helps only sometimes) |
| `a = 1 AND c = 3` | ✅ on `a` only (`c` filtered with Index Condition Pushdown) |
| `a = 1 AND b > 5 AND c = 3` | ✅ on `a`, `b`; **the range on b stops the use of c** |
| `a = 1 ORDER BY b` | ✅ no filesort |

**Column-ordering guideline (ERS):** **E**quality columns first, then **R**ange or **S**ort columns.

```sql
-- Query: a customer's recent orders, newest first
SELECT id, total FROM orders
WHERE customer_id = ? AND created_at >= NOW() - INTERVAL 90 DAY
ORDER BY created_at DESC LIMIT 20;
-- Index: (customer_id, created_at): equality, then range/sort
CREATE INDEX idx_orders_customer_created ON orders (customer_id, created_at);
```

**Architect's view.** Design indexes from **query patterns**, not columns. One well-designed composite index usually beats three single-column indexes; index merge is rarely as good.

---

## 33. Covering indexes

**Concept.** If an index contains **every column the query needs**, InnoDB answers from the index alone, with no clustered-index lookup. `EXPLAIN` shows `Using index`.

Remember that every secondary index already includes the PK.

```sql
-- Needs only customer_id, created_at, total, plus id (the PK, implicit)
CREATE INDEX idx_orders_cust_created_total ON orders (customer_id, created_at, total);

EXPLAIN SELECT id, created_at, total FROM orders WHERE customer_id = 7 ORDER BY created_at DESC LIMIT 20;
-- Extra: Using index  (covering)
```

**Deferred join**: use a covering index to find the page of ids, then fetch the full rows:
```sql
SELECT o.* FROM orders o
JOIN (SELECT id FROM orders WHERE customer_id = 7 ORDER BY created_at DESC LIMIT 20 OFFSET 1000) t
USING (id);
```

**Trade-off.** Wider indexes mean more write cost and memory. Cover your **hottest** queries only.

---

## 34. Index cardinality and selectivity

- **Cardinality**: the estimated number of distinct values in an index column (`SHOW INDEX` → `Cardinality`).
- **Selectivity**: cardinality ÷ row count. Close to 1 (unique email) is excellent. Close to 0 (`status` with 4 values, a boolean) is poor on its own.

The optimizer estimates rows from **index dives** (it samples the B-tree for ranges) and from **statistics**:

```sql
SHOW INDEX FROM orders;
ANALYZE TABLE orders;                                   -- refresh persistent stats
SELECT COUNT(DISTINCT status)/COUNT(*) FROM orders;     -- manual selectivity check

-- Histograms: distribution stats for NON-indexed columns (8.0+)
ANALYZE TABLE orders UPDATE HISTOGRAM ON status, total WITH 64 BUCKETS;
SELECT * FROM information_schema.column_statistics WHERE table_name = 'orders';
```

Guidelines:
- Low-selectivity columns are still useful as the **leading equality column of a composite index** (`(status, created_at)` for "the newest PAID orders"), or when the data is skewed (1% `NEW` rows among 99% `SHIPPED`).
- If a predicate matches more than roughly 20–30% of rows, a full scan is often cheaper than an index scan with lookups. The optimizer knows this, so do not fight it with `FORCE INDEX` unless you have measured.
- Stale statistics produce bad plans. `innodb_stats_auto_recalc` refreshes them after about 10% of rows change. Run `ANALYZE` after bulk loads.
