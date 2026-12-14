# Lab 03 – Internals, Storage and Indexes (topics 23–34)

Docs: [03-internals-and-storage.md](../../docs/03-internals-and-storage.md)

You work on `lab03.orders`, a 200k-row copy of `shop.orders` that has **no secondary indexes**, so every index you add has a measurable effect.
Reference answers: `docker compose exec -T mysql mysql -uroot -proot -t shop < lab-03-internals-indexes/solutions.sql` (takes about 1 minute).

## Exercises

**3.1 Query lifecycle (topic 23).** For `SELECT * FROM lab03.orders WHERE customer_id = 42`, show the plan in `FORMAT=TREE`. Then capture the optimizer trace and find the `rows_estimation` and `considered_execution_plans` sections.

**3.2 InnoDB vs MyISAM (topic 24).** Create a MyISAM table and try to write to it inside a multi-statement transaction. This server runs with `enforce_gtid_consistency=ON`; what happens? Then show that an InnoDB insert is undone by `ROLLBACK`.

**3.3 InnoDB architecture and buffer pool (topics 25, 26).**
- a. From `SHOW ENGINE INNODB STATUS`, find the *BUFFER POOL AND MEMORY*, *TRANSACTIONS* and *LOG* sections.
- b. Compute the buffer pool hit ratio from `performance_schema.global_status`.
- c. List the five tables using the most buffer pool memory.

**3.4 Redo and undo (topic 27).** Show `innodb_redo_log_capacity` and `innodb_flush_log_at_trx_commit`, and the history list length (`innodb_metrics`, `trx_rseg_history_len`). Then, in a **second terminal**, open a transaction, run a `SELECT`, and leave it open while you run updates here. Does the history list length grow?

**3.5 Binlog (topic 28).** Update one row, then find its events with `SHOW BINARY LOG STATUS` and `SHOW BINLOG EVENTS IN '<file>' FROM <position>`. The `mysql:8.4` image does not ship `mysqlbinlog`. To decode the row images, copy the file out and use `mysqlbinlog` from a local MySQL install:
```bash
docker cp mysql-lab:/var/lib/mysql/binlog.000002 .
mysqlbinlog --base64-output=DECODE-ROWS -vv binlog.000002 | tail -30
```

**3.6 Tablespaces (topic 29).** List the largest tablespaces and their files. Delete half of the `lab03.orders` copy: does the file shrink? What does `OPTIMIZE TABLE` do?

**3.7 Clustered index and PK choice (topics 30, 31).** Insert 50,000 rows into two tables: one with an `AUTO_INCREMENT` PK, one with a random `CHAR(36)` UUID PK. Compare insert time and on-disk size, and explain the difference.

**3.8 B-tree features (topic 31).** On a copy of `customer`, make `WHERE LOWER(email) = ?` use an index (functional index). Add a descending index. Make an index invisible and watch the plan change.

**3.9 Composite indexes (topic 32).** Add `(customer_id, status, created_at)` and predict which of these use it, and how many columns (`key_len`), before running `EXPLAIN`:
`customer_id = 42` · `status = 'NEW'` · `customer_id = 42 AND created_at > ...` · `customer_id = 42 AND status = 'PAID' ORDER BY created_at` · `customer_id = 42 AND status IN (...) AND created_at > ...`

**3.10 Covering index (topic 33).** Make `SELECT id, created_at, total FROM lab03.orders WHERE customer_id = ? ORDER BY created_at DESC LIMIT 20` show `Using index`. Then write a deferred-join version of a deep page.

**3.11 Cardinality and selectivity (topic 34).** Compute the selectivity of `status`, `customer_id` and `id`. Run `SHOW INDEX` and compare `Cardinality` with your numbers. Create a histogram on `status`, then compare the `EXPLAIN` row estimate for `status = 'NEW'` before and after.
