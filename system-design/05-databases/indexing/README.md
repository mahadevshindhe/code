# Indexing

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

An index is a second copy of some columns, kept in a structure that answers a predicate without reading the whole table. Every index makes some reads cheaper and every write more expensive.

| Structure | Used by | Good at | Cost |
|---|---|---|---|
| **B+ tree** | PostgreSQL, MySQL InnoDB, Oracle, SQL Server; most secondary indexes | Point lookups, ranges, `ORDER BY`, prefix matches; reads in O(log_F n) pages with fan-out F in the hundreds | Random in-place writes; page splits; fragmentation |
| **LSM tree** | RocksDB, Cassandra, ScyllaDB, LevelDB, HBase; MyRocks, TiKV, CockroachDB (Pebble) | Very high write throughput (sequential writes only) | Reads may check several files; compaction uses I/O and space |
| **Hash index** | Redis, Memcached, PostgreSQL `HASH`, in-memory engines | O(1) equality | No ranges, no ordering |
| **Inverted index** | Elasticsearch/Lucene, PostgreSQL GIN | "Which documents contain term X?" Full-text, arrays, `jsonb` | Expensive updates; segment merging |
| **Bitmap / BRIN** | Analytic stores; PostgreSQL BRIN | Low-cardinality columns; huge naturally ordered tables (time) | Bad for frequent updates (bitmap); coarse (BRIN) |
| **Spatial (R-tree, GiST)** | PostGIS, MySQL spatial | Geometry and nearest-neighbour queries | Specialized |

### Clustered vs secondary

- **Clustered (InnoDB, SQL Server clustered index):** the table *is* the primary-key B+ tree. Secondary indexes store the primary key, so a secondary lookup is two tree descents. A random UUID primary key scatters inserts across the whole tree.
- **Heap (PostgreSQL):** rows live in an unordered heap; every index (including the PK) points at a tuple ID. Updates that change no indexed column can stay on the same page (HOT updates) and skip index maintenance.

### Composite and covering indexes

- An index on `(a, b, c)` is sorted by `a`, then `b`, then `c`. It serves `a = ?`, `a = ? AND b = ?`, `a = ? AND b > ?` and `ORDER BY a, b`. It does **not** serve `b = ?` alone (the **leftmost-prefix rule**).
- Put **equality columns first, then the range or sort column.** `(status, created_at)` serves `WHERE status = 'OPEN' ORDER BY created_at` with no sort step.
- **Covering index:** if every column the query needs is in the index (`INCLUDE (...)` in PostgreSQL / SQL Server, or extra trailing columns in MySQL), the table is never read: an *index-only scan*.
- **Partial index:** `CREATE INDEX ... WHERE status = 'OPEN'` indexes only the rows queries look at.
- **Expression index:** `CREATE INDEX ON users (lower(email))` matches `WHERE lower(email) = ?`.

## 2. Why It Matters for an Architect

- **Most database performance problems are missing or wrong indexes**, and the fix is cheap when found early: one `EXPLAIN` in a code review.
- **Indexes are a write tax.** A table with 9 indexes does 10 tree updates per insert. Write-heavy tables (events, logs) need few indexes, or an LSM engine.
- **The engine choice is an index choice.** B+ tree engines favor read-heavy OLTP; LSM engines favor ingest-heavy workloads (metrics, feeds, IoT) and SSD-friendly sequential writes.
- **Primary key design has storage consequences:** random UUIDv4 keys in a clustered index cause page splits and a cold buffer pool. UUIDv7 or a sequence keeps inserts at the right edge.
- **Index size competes for memory.** An index that doesn't fit in the buffer pool turns every lookup into disk reads.

## 3. Scenario: Why B+ Trees Are Shallow

[`BPlusTree`](src/main/java/com/sysdesign/indexing/BPlusTree.java) stores 1,000,000 keys at different page sizes. [`IndexingDemo`](src/main/java/com/sysdesign/indexing/IndexingDemo.java) prints the tree height and page reads per lookup for 4, 16, 100 and 400 keys per page.

Height is about log_F(n). With 4 keys per page the tree is about ten levels deep; at a realistic fan-out of a few hundred it is three. A binary search tree would need about 20 node reads. The upper levels are small and stay in the buffer pool, so a lookup on a billion-row table is usually one or two real I/Os.

Splits are the write cost: when a page overflows it splits in two and pushes a separator key to its parent. Only a root split makes the tree taller, so every leaf is always at the same depth.

## 4. Scenario: Range Scans

The leaves are chained. A range query descends once, then follows `next` pointers. The demo prints page reads for 10, 1,000 and 100,000 keys: the cost is the tree height plus one page per leaf touched, proportional to the result, not to the table. This is why `ORDER BY indexed_col LIMIT 20` is cheap and why keyset pagination (`WHERE id > ? ORDER BY id LIMIT 20`) beats `OFFSET`.

## 5. Scenario: LSM Trees, Bloom Filters and Compaction

[`LsmTree`](src/main/java/com/sysdesign/indexing/LsmTree.java) takes 200,000 writes over 20,000 keys with a 2,000-entry memtable:

- **Writes** go to a sorted in-memory memtable (plus a write-ahead log in real systems). A full memtable is flushed as an immutable sorted file, an SSTable. No write ever reads or rewrites existing data.
- **Reads of absent keys** are the worst case: without filters, every SSTable is binary-searched. With a [`BloomFilter`](src/main/java/com/sysdesign/indexing/BloomFilter.java) per SSTable (1% false positives, about 10 bits per key) nearly every file is skipped.
- **Deletes** write a tombstone. The old value stays on disk until compaction merges past it.
- **Compaction** merges SSTables into one, so reads touch one file again. The demo prints the resulting **write amplification**: every entry has now been written more than once. Real engines choose a strategy:
  - **Size-tiered** (Cassandra default): merge similar-sized files. Low write amplification, high space and read amplification.
  - **Leveled** (RocksDB, LevelDB): each level is 10× the previous, with non-overlapping key ranges. Reads touch about one file per level; write amplification is 10–30×.

The RUM conjecture states the trade-off: you can optimize two of **R**ead, **U**pdate (write) and **M**emory (space) overhead, never all three.

## 6. Scenario: The Leftmost-Prefix Rule

[`CompositeIndex`](src/main/java/com/sysdesign/indexing/CompositeIndex.java) indexes 100,000 rows on `(country, city)`. The demo prints entries examined for:

- `country = ? AND city = ?`: one contiguous range, about the size of the result.
- `country = ?`: one contiguous range, larger.
- `city = ?`: the entries for one city are spread through every country's range, so all 100,000 entries are read. A real optimizer would choose a full table scan, a skip scan (Oracle, MySQL 8, PostgreSQL 18), or you add an index that starts with `city`.

## 7. Reading a Plan

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, total FROM orders WHERE customer_id = 42 AND status = 'OPEN' ORDER BY created_at DESC LIMIT 20;
```

Look for:

- `Seq Scan` on a large table where a few rows are expected: a missing index.
- `Index Scan` followed by a `Sort`: the index doesn't match the `ORDER BY`. Add the sort column after the equality columns.
- `Rows Removed by Filter` much larger than the rows returned: the index is not selective for this predicate.
- `Heap Fetches` in an `Index Only Scan`: the visibility map is stale (run `VACUUM`) or the index is not covering.
- Estimated rows far from actual rows: stale statistics (`ANALYZE`) or correlated columns (`CREATE STATISTICS`).

Common reasons an index is not used: a function or cast applied to the column (`WHERE date(created_at) = ...`), a leading wildcard (`LIKE '%abc'`), an implicit type conversion (comparing a `varchar` column with a number in MySQL), `OR` across different columns, or low selectivity where a scan really is cheaper.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Engine | B+ tree: predictable reads, in-place updates | LSM: fast sequential writes, compaction debt, read amplification |
| Number of indexes | Few: fast writes, some slow queries | Many: fast reads, slow writes, more memory |
| Composite column order | Equality first: serves the most queries | Range first: only serves queries filtering on it |
| Covering index | Index-only scans | Bigger index, more write cost |
| Primary key | Sequential (bigint, UUIDv7): right-edge inserts, compact | Random (UUIDv4): globally unique without coordination, page splits |
| Compaction | Size-tiered: cheap writes | Leveled: cheap reads, bounded space |

## 9. Anti-patterns

- **Indexing every column "just in case".** Each one slows every write and competes for memory.
- **Separate single-column indexes** instead of one composite index that matches the query.
- **Functions on indexed columns** in `WHERE` clauses.
- **Random UUIDv4 primary keys** on large InnoDB tables.
- **`OFFSET` pagination** deep into a table: it reads and discards every skipped row.
- **Not indexing foreign keys** (PostgreSQL doesn't do it automatically): deletes on the parent scan the child table, and joins are slow.
- **Building an index on a busy production table without `CONCURRENTLY`** (PostgreSQL) or an online DDL option (MySQL `ALGORITHM=INPLACE, LOCK=NONE`, gh-ost).

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Declare indexes | Flyway SQL migrations ([Schema Migrations](../schema-migrations-flyway)); `@Table(indexes = @Index(...))` documents them but should not create them in production |
| See the plan | `EXPLAIN (ANALYZE, BUFFERS)`; `pg_stat_statements` for the top queries; MySQL `performance_schema` |
| Find unused indexes | PostgreSQL `pg_stat_user_indexes.idx_scan = 0` |
| Keyset pagination | Spring Data `ScrollPosition.keyset()` / `Window<T>` (Spring Data 3.1+) |
| Embedded LSM | RocksDB JNI (`org.rocksdb:rocksdbjni`), used by Kafka Streams state stores |
| Sequential UUIDs | UUIDv7 (`com.github.f4b6a3:uuid-creator`, Hibernate 6.5+ `@UuidGenerator(style = VERSION_7)`) |

## 11. Design Checklist

- [ ] Every frequent query has an index matching its equality columns, then range/sort column
- [ ] Foreign keys indexed
- [ ] Hot queries checked with `EXPLAIN ANALYZE` on production-sized data
- [ ] Index count justified on write-heavy tables
- [ ] Primary key type chosen for insert locality
- [ ] Unused and duplicate indexes reviewed periodically
- [ ] Index builds on live tables use online/concurrent options

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`BPlusTree`](src/main/java/com/sysdesign/indexing/BPlusTree.java) | Insert with leaf/inner splits, point lookup, linked-leaf range scan, page-read counting |
| [`LsmTree`](src/main/java/com/sysdesign/indexing/LsmTree.java) | Memtable, SSTable flush, tombstones, full compaction, write amplification |
| [`BloomFilter`](src/main/java/com/sysdesign/indexing/BloomFilter.java) | Sized from n and the false-positive rate; double hashing |
| [`CompositeIndex`](src/main/java/com/sysdesign/indexing/CompositeIndex.java) | The leftmost-prefix rule on a sorted composite key |
| [`IndexingDemo`](src/main/java/com/sysdesign/indexing/IndexingDemo.java) | Runs all four scenarios |

### Run it

From `05-databases/`:

```bash
mvn test -pl indexing
java -cp indexing/target/classes com.sysdesign.indexing.IndexingDemo
```

---

## 13. Interview Questions

1. **Why do databases use B+ trees rather than binary trees or hash tables?**
   High fan-out means three or four page reads for billions of rows, and sorted, linked leaves support ranges and ordering. Hash tables support only equality.

2. **B-tree vs LSM tree?**
   B-trees update pages in place: good read latency, random writes. LSM trees buffer and write sequentially: high write throughput, reads may check several files, background compaction costs I/O. Choose by read/write ratio and latency needs.

3. **What does a Bloom filter do in an LSM tree?**
   It tells a reader that an SSTable definitely doesn't contain a key, so point reads for absent or old keys skip most files. Around 10 bits per key gives about 1% false positives.

4. **Given an index on (a, b, c), which queries can use it?**
   `a`, `a,b`, `a,b,c` equality; `a = ? AND b > ?`; `ORDER BY a, b`. Not `b` or `c` alone, and not `a > ? AND b = ?` for the `b` part.

5. **What is a covering index?**
   An index that contains every column the query reads, so the table is never touched (index-only scan).

6. **Why can too many indexes hurt?**
   Each insert, update of an indexed column, and delete must update every index; indexes also take memory and disk and make the optimizer's job harder.

7. **What is write amplification?**
   Bytes written to storage per byte the application wrote. LSM compaction, B-tree page rewrites, and the WAL all contribute; it drives SSD wear and throughput limits.

8. **Why is a random UUID primary key slow in MySQL?**
   InnoDB clusters rows by primary key, so random keys insert into random pages: page splits, half-empty pages and a working set the size of the whole table. Use a sequence or UUIDv7.

9. **The query has an index but the plan shows a sequential scan. Why?**
   Low selectivity (a scan is cheaper), stale statistics, a function or cast on the column, a type mismatch, or a leading wildcard.

---

## 14. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 3 (Storage and Retrieval)
- Alex Petrov, *Database Internals*, part I
- Markus Winand, *SQL Performance Explained* and use-the-index-luke.com
- O'Neil et al., *The Log-Structured Merge-Tree (LSM-Tree)* (1996)
- Athanassoulis et al., *Designing Access Methods: The RUM Conjecture* (EDBT 2016)
- RocksDB wiki, *Leveled Compaction* and *RocksDB Tuning Guide*
- PostgreSQL docs, *Indexes* chapter and *Using EXPLAIN*
