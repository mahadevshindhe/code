# Lab 05 – Performance Engineering (topics 49–62)

Docs: [05-performance-engineering.md](../../docs/05-performance-engineering.md)

Work on `lab05.orders`, a 200k-row copy with only a PK. Reference answers:
`docker compose exec -T mysql mysql -uroot -proot -t shop < lab-05-performance/solutions.sql` (takes about 1 minute).
The Java-side topics (55 N+1 in an ORM, 56 connection pooling, 59 caching, 62 load testing) have hands-on tests in **lab 08**.

## Exercises

**5.1 Optimize a slow query (topics 49, 50, 53, 54).** The dashboard query below is slow:
```sql
SELECT o.id, o.total, c.email FROM lab05.orders o JOIN shop.customer c ON c.id = o.customer_id
WHERE o.status = 'NEW' AND o.created_at >= '2026-11-01' ORDER BY o.created_at DESC LIMIT 50;
```
Run `EXPLAIN ANALYZE`, find the full table scan and the sort, and design one index that removes both. Compare the actual time before and after.

**5.2 Slow query log (topic 51).** The lab server logs queries slower than 0.2 s. Trigger one, then read the log:
```bash
docker compose exec mysql tail -n 20 /var/lib/mysql/slow.log
```
The image ships no `mysqldumpslow`. Group the slow statements by fingerprint with Performance Schema instead (5.7). Optional: install Percona Toolkit locally and run `pt-query-digest`.

**5.3 Index hygiene (topic 52).** Add a redundant index `(customer_id)` next to `(customer_id, created_at)`. Find it with `sys.schema_redundant_indexes`. Make it invisible, confirm nothing breaks, then drop it. Also list unused indexes (`sys.schema_unused_indexes`).

**5.4 N+1 at the SQL level (topic 55).** A stored procedure simulates an ORM loading 200 orders, then each customer separately. Compare its statement count and time (`events_statements_summary_by_program`) with a single join.

**5.5 Offset vs keyset pagination (topic 57).** Fetch page 7,500 (20 rows per page) of all orders sorted by `(created_at, id)` with `OFFSET`, then the same page with a keyset predicate, written two ways: `(created_at, id) > (?, ?)` and `created_at > ? OR (created_at = ? AND id > ?)`. Compare the `EXPLAIN ANALYZE` actual rows and time. One of them has a surprise.

**5.6 Batch inserts (topic 58).** Insert 5,000 rows three ways and time each: single-row autocommit inserts, the same in one transaction, and one multi-row insert. Explain the 10–100× spread. (Lab 08 repeats this through JDBC with `rewriteBatchedStatements`.)

**5.7 Performance Schema and sys (topics 60, 61).** Reset the statement statistics, run a small workload, then report:
- the top 5 digests by total latency;
- statements doing full scans;
- rows examined vs rows sent;
- current connections per user (`sys.user_summary`).

**5.8 Connections (topic 56).** Read `max_connections`, `Threads_connected`, `Threads_running`, `Max_used_connections`, `Threads_created` and `Connections`, and explain what a growing `Threads_created` tells you.

**5.9 Caching (topic 59).** Confirm the query cache is gone (`@@have_query_cache`). Then measure a cold vs warm buffer pool for one table: time a full scan of `lab05.orders` right after creating it, and again.

**5.10 Load testing (topic 62).** Lab 08's `LoadTest` drives MySQL through HikariCP with N threads and reports throughput and p50/p95/p99. Run it with 4, 16 and 64 threads: where does latency start to climb? Optional, if you have sysbench installed:
```bash
sysbench oltp_read_write --mysql-host=127.0.0.1 --mysql-port=3307 --mysql-user=root --mysql-password=root \
  --mysql-db=sbtest --tables=4 --table-size=100000 prepare   # create sbtest first
sysbench oltp_read_write ... --threads=16 --time=60 --report-interval=10 --percentile=99 run
```
