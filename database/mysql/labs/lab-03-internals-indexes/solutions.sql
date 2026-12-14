-- Lab 03 solutions. Run: docker compose exec -T mysql mysql -uroot -proot -t shop < lab-03-internals-indexes/solutions.sql
DROP DATABASE IF EXISTS lab03;
CREATE DATABASE lab03;
USE shop;

-- copy of orders with only the PK (CREATE TABLE ... LIKE copies indexes, so drop the secondary one)
CREATE TABLE lab03.orders LIKE shop.orders;
ALTER TABLE lab03.orders DROP INDEX idx_orders_customer_created;
INSERT INTO lab03.orders SELECT * FROM shop.orders;
ANALYZE TABLE lab03.orders;

-- 3.1 Query lifecycle -------------------------------------------------------
EXPLAIN FORMAT=TREE SELECT * FROM lab03.orders WHERE customer_id = 42;   -- Table scan + Filter: no index yet
SET optimizer_trace = 'enabled=on';
SELECT COUNT(*) FROM lab03.orders WHERE customer_id = 42;
SELECT JSON_EXTRACT(trace, '$**.rows_estimation') AS rows_estimation,
       JSON_EXTRACT(trace, '$**.considered_execution_plans[0].best_access_path') AS best_access_path
FROM information_schema.optimizer_trace;
SET optimizer_trace = 'enabled=off';

-- 3.2 InnoDB vs MyISAM ------------------------------------------------------
CREATE TABLE lab03.t_myisam (id INT PRIMARY KEY) ENGINE = MyISAM;
CREATE TABLE lab03.t_innodb (id INT PRIMARY KEY) ENGINE = InnoDB;
START TRANSACTION;
INSERT INTO lab03.t_innodb VALUES (1);
CALL try_sql('INSERT INTO lab03.t_myisam VALUES (1)');   -- 1785: GTID consistency forbids non-transactional writes in a transaction
ROLLBACK;
SELECT (SELECT COUNT(*) FROM lab03.t_innodb) AS innodb_rows_after_rollback,
       (SELECT COUNT(*) FROM lab03.t_myisam) AS myisam_rows;
-- Without GTID enforcement, the MyISAM row would have survived the ROLLBACK (no undo log).

-- 3.3 InnoDB architecture and buffer pool ----------------------------------
-- a. SHOW ENGINE INNODB STATUS\G    (run it interactively; it prints one big text block)
SELECT ROUND(100 * (1 - r.v / rr.v), 3) AS buffer_pool_hit_pct                           -- b
FROM (SELECT variable_value v FROM performance_schema.global_status WHERE variable_name = 'Innodb_buffer_pool_reads') r,
     (SELECT variable_value v FROM performance_schema.global_status WHERE variable_name = 'Innodb_buffer_pool_read_requests') rr;
SELECT @@innodb_buffer_pool_size / 1024 / 1024 AS pool_mb, @@innodb_buffer_pool_instances AS instances;
SELECT object_schema, object_name, allocated, pages                                       -- c
FROM sys.innodb_buffer_stats_by_table ORDER BY pages DESC LIMIT 5;

-- 3.4 Redo and undo --------------------------------------------------------
SELECT @@innodb_redo_log_capacity / 1024 / 1024 AS redo_mb, @@innodb_flush_log_at_trx_commit AS flush_at_commit,
       @@sync_binlog AS sync_binlog;
SELECT name, count AS history_list_length FROM information_schema.innodb_metrics WHERE name = 'trx_rseg_history_len';
-- With another session holding an open read view (START TRANSACTION; SELECT ... ;) re-run the query
-- above after some updates: the number grows because purge cannot remove old row versions.

-- 3.5 Binlog ---------------------------------------------------------------
SHOW BINARY LOG STATUS;
UPDATE shop.account SET balance = balance WHERE id = 1;   -- no-op update: not logged (no row changed)
UPDATE shop.account SET balance = balance + 0.01 WHERE id = 3;
UPDATE shop.account SET balance = balance - 0.01 WHERE id = 3;
SELECT @@binlog_format AS fmt, @@binlog_row_image AS row_image, @@gtid_mode AS gtid_mode, @@gtid_executed AS gtid_executed;
-- SHOW BINLOG EVENTS IN '<file from SHOW BINARY LOG STATUS>' FROM <position>;  shows Gtid / Query BEGIN / Table_map / Update_rows / Xid

-- 3.6 Tablespaces ----------------------------------------------------------
SELECT name, ROUND(file_size / 1024 / 1024, 1) AS file_mb, ROUND(allocated_size / 1024 / 1024, 1) AS alloc_mb
FROM information_schema.innodb_tablespaces WHERE name LIKE 'shop/%' OR name LIKE 'lab03/%' ORDER BY file_size DESC LIMIT 6;
DELETE FROM lab03.orders WHERE id % 2 = 0;
SELECT ROUND(file_size / 1024 / 1024, 1) AS file_mb_after_delete FROM information_schema.innodb_tablespaces WHERE name = 'lab03/orders';
OPTIMIZE TABLE lab03.orders;   -- InnoDB: "recreate + analyze" (rebuild), reclaims the freed pages
SELECT ROUND(file_size / 1024 / 1024, 1) AS file_mb_after_optimize FROM information_schema.innodb_tablespaces WHERE name = 'lab03/orders';
-- restore the full copy for the next exercises
TRUNCATE lab03.orders;
INSERT INTO lab03.orders SELECT * FROM shop.orders;
ANALYZE TABLE lab03.orders;

-- 3.7 PK choice: sequential vs random ---------------------------------------
CREATE TABLE lab03.pk_seq  (id BIGINT AUTO_INCREMENT PRIMARY KEY, payload CHAR(100) NOT NULL);
CREATE TABLE lab03.pk_uuid (id CHAR(36) PRIMARY KEY, payload CHAR(100) NOT NULL);
SET SESSION cte_max_recursion_depth = 100000;
SET @t0 = NOW(6);
INSERT INTO lab03.pk_seq (payload) WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 50000) SELECT REPEAT('x', 100) FROM s;
SET @t1 = NOW(6);
-- UUID() text puts the fastest-changing time bits first, so consecutive values land far apart in the index
INSERT INTO lab03.pk_uuid WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 50000) SELECT UUID(), REPEAT('x', 100) FROM s;
SET @t2 = NOW(6);
ANALYZE TABLE lab03.pk_seq, lab03.pk_uuid;
SELECT TIMESTAMPDIFF(MICROSECOND, @t0, @t1) / 1000 AS seq_ms, TIMESTAMPDIFF(MICROSECOND, @t1, @t2) / 1000 AS random_ms;
SELECT table_name, ROUND(data_length / 1024 / 1024, 2) AS data_mb, ROUND(data_free / 1024 / 1024, 2) AS free_mb
FROM information_schema.tables WHERE table_schema = 'lab03' AND table_name LIKE 'pk_%';
-- Random keys insert into random leaf pages: page splits leave pages ~half full (bigger data_mb) and
-- touch many more pages. The gap grows sharply once the table no longer fits in the buffer pool.

-- 3.8 B-tree features -------------------------------------------------------
CREATE TABLE lab03.customer LIKE shop.customer;
INSERT INTO lab03.customer SELECT * FROM shop.customer;
EXPLAIN SELECT id FROM lab03.customer WHERE LOWER(email) = 'user42@example.com';    -- type index: reads ALL 10k entries of the email index, no lookup
CREATE INDEX idx_email_lower ON lab03.customer ((LOWER(email)));
EXPLAIN SELECT id FROM lab03.customer WHERE LOWER(email) = 'user42@example.com';    -- ref on idx_email_lower
CREATE INDEX idx_created_desc ON lab03.customer (created_at DESC);
EXPLAIN SELECT id, created_at FROM lab03.customer ORDER BY created_at DESC LIMIT 5; -- index scan, no filesort
ALTER TABLE lab03.customer ALTER INDEX idx_email_lower INVISIBLE;
EXPLAIN SELECT id FROM lab03.customer WHERE LOWER(email) = 'user42@example.com';    -- back to the full index scan
ALTER TABLE lab03.customer ALTER INDEX idx_email_lower VISIBLE;

-- 3.9 Composite index: leftmost prefix --------------------------------------
CREATE INDEX idx_cust_status_created ON lab03.orders (customer_id, status, created_at);
-- key_len: customer_id BIGINT = 8, status ENUM = 1, created_at TIMESTAMP = 4
EXPLAIN SELECT id FROM lab03.orders WHERE customer_id = 42;                                       -- ref, key_len 8
EXPLAIN SELECT id FROM lab03.orders WHERE status = 'NEW';                                         -- no leading column: type index = full index scan of 200k entries
EXPLAIN SELECT id FROM lab03.orders WHERE customer_id = 42 AND created_at > '2026-06-01';          -- key_len 8 + ICP for created_at
EXPLAIN SELECT id FROM lab03.orders WHERE customer_id = 42 AND status = 'PAID' ORDER BY created_at;-- key_len 9, no filesort
EXPLAIN SELECT id FROM lab03.orders
WHERE customer_id = 42 AND status IN ('NEW', 'PAID') AND created_at > '2026-06-01';               -- range, key_len 13

-- 3.10 Covering index + deferred join -------------------------------------
EXPLAIN SELECT id, created_at, total FROM lab03.orders WHERE customer_id = 42 ORDER BY created_at DESC LIMIT 20;
CREATE INDEX idx_cust_created_total ON lab03.orders (customer_id, created_at, total);
EXPLAIN SELECT id, created_at, total FROM lab03.orders WHERE customer_id = 42 ORDER BY created_at DESC LIMIT 20; -- Using index

EXPLAIN SELECT o.* FROM lab03.orders o
JOIN (SELECT id FROM lab03.orders WHERE customer_id = 42 ORDER BY created_at DESC LIMIT 5 OFFSET 10) page USING (id);

-- 3.11 Cardinality, selectivity, histograms ---------------------------------
SELECT COUNT(DISTINCT status) / COUNT(*)      AS sel_status,
       COUNT(DISTINCT customer_id) / COUNT(*) AS sel_customer,
       COUNT(DISTINCT id) / COUNT(*)          AS sel_id
FROM lab03.orders;
SELECT index_name, seq_in_index, column_name, cardinality
FROM information_schema.statistics WHERE table_schema = 'lab03' AND table_name = 'orders' ORDER BY index_name, seq_in_index;

CREATE TABLE lab03.orders_nh (PRIMARY KEY (id)) AS SELECT id, status, total FROM lab03.orders;
ANALYZE TABLE lab03.orders_nh;
EXPLAIN SELECT id FROM lab03.orders_nh WHERE status = 'NEW';        -- filtered: a guess (25% here), the data says 2%
ANALYZE TABLE lab03.orders_nh UPDATE HISTOGRAM ON status WITH 8 BUCKETS;
EXPLAIN SELECT id FROM lab03.orders_nh WHERE status = 'NEW';        -- filtered: ~2% from the histogram
SELECT column_name, JSON_EXTRACT(histogram, '$."histogram-type"') AS type, JSON_EXTRACT(histogram, '$.buckets') AS buckets
FROM information_schema.column_statistics WHERE schema_name = 'lab03' AND table_name = 'orders_nh';
