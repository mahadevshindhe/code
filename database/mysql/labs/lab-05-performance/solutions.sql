-- Lab 05 solutions. Run: docker compose exec -T mysql mysql -uroot -proot -t shop < lab-05-performance/solutions.sql
DROP DATABASE IF EXISTS lab05;
CREATE DATABASE lab05;
USE shop;
CREATE TABLE lab05.orders LIKE shop.orders;
ALTER TABLE lab05.orders DROP INDEX idx_orders_customer_created;
INSERT INTO lab05.orders SELECT * FROM shop.orders;
ANALYZE TABLE lab05.orders;

-- 5.9 (run first, while the copy is cold) ------------------------------------------
SELECT @@have_query_cache AS have_query_cache;   -- NO: the query cache was removed in 8.0 (variable kept for compatibility)
SET @t = NOW(6); SELECT COUNT(*), SUM(total) FROM lab05.orders; SELECT TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000 AS first_scan_ms;
SET @t = NOW(6); SELECT COUNT(*), SUM(total) FROM lab05.orders; SELECT TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000 AS second_scan_ms;
-- The pages were just written, so both scans are mostly served from the buffer pool. After a server
-- restart (docker compose restart) the first scan reads from disk: compare again.

-- 5.1 Optimize a slow query ---------------------------------------------------------
EXPLAIN ANALYZE
SELECT o.id, o.total, c.email FROM lab05.orders o JOIN customer c ON c.id = o.customer_id
WHERE o.status = 'NEW' AND o.created_at >= '2026-11-01' ORDER BY o.created_at DESC LIMIT 50;
-- Before: Table scan on o (200k rows) -> Filter -> Sort -> Nested loop to customer (PRIMARY).

CREATE INDEX idx_status_created ON lab05.orders (status, created_at);   -- equality first, then range/sort (ERS)
EXPLAIN ANALYZE
SELECT o.id, o.total, c.email FROM lab05.orders o JOIN customer c ON c.id = o.customer_id
WHERE o.status = 'NEW' AND o.created_at >= '2026-11-01' ORDER BY o.created_at DESC LIMIT 50;
-- After: Index range scan (reverse) on idx_status_created, no sort, stops after 50 rows.

-- 5.2 Slow query log --------------------------------------------------------------
SELECT @@slow_query_log AS on_, @@long_query_time AS threshold_s, @@slow_query_log_file AS file;
SELECT SLEEP(0.3) AS slow_on_purpose;   -- appears in slow.log

-- 5.3 Index hygiene -----------------------------------------------------------------
CREATE INDEX idx_cust_created ON lab05.orders (customer_id, created_at);
CREATE INDEX idx_cust ON lab05.orders (customer_id);                    -- redundant: prefix of idx_cust_created
SELECT redundant_index_name, dominant_index_name, sql_drop_index
FROM sys.schema_redundant_indexes WHERE table_schema = 'lab05';
ALTER TABLE lab05.orders ALTER INDEX idx_cust INVISIBLE;
EXPLAIN SELECT id FROM lab05.orders WHERE customer_id = 42;               -- still uses idx_cust_created
ALTER TABLE lab05.orders DROP INDEX idx_cust;
SELECT object_schema, object_name, index_name FROM sys.schema_unused_indexes
WHERE object_schema IN ('shop', 'lab05') LIMIT 10;   -- "unused since the server started": judge over a full business cycle

-- 5.4 N+1 at the SQL level --------------------------------------------------------
CALL sys.ps_truncate_all_tables(FALSE);
DROP PROCEDURE IF EXISTS lab05.n_plus_one;
DELIMITER //
CREATE PROCEDURE lab05.n_plus_one()
BEGIN
  DECLARE done INT DEFAULT 0;
  DECLARE v_customer BIGINT UNSIGNED;
  DECLARE cur CURSOR FOR SELECT customer_id FROM lab05.orders WHERE status = 'NEW' ORDER BY id LIMIT 200;  -- the "1"
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;
  OPEN cur;
  fetch_loop: LOOP
    FETCH cur INTO v_customer;
    IF done THEN LEAVE fetch_loop; END IF;
    SELECT email INTO @ignored FROM shop.customer WHERE id = v_customer;                         -- the "N"
  END LOOP;
  CLOSE cur;
END //
DELIMITER ;
CALL lab05.n_plus_one();
SELECT o.id, c.email FROM lab05.orders o JOIN customer c ON c.id = o.customer_id                -- the fix: one join
WHERE o.status = 'NEW' ORDER BY o.id LIMIT 200;
SELECT object_name AS program, count_star AS calls, count_statements AS statements_run,
       ROUND(sum_timer_wait / 1e9, 1) AS total_ms
FROM performance_schema.events_statements_summary_by_program WHERE object_name = 'n_plus_one';
SELECT LEFT(digest_text, 70) AS digest, count_star AS executions, ROUND(sum_timer_wait / 1e9, 1) AS total_ms
FROM performance_schema.events_statements_summary_by_digest WHERE digest_text LIKE 'SELECT `o` . `id` , `c` . `email`%';
-- 200 single-row lookups inside the procedure vs 1 join. Over a network each of those
-- would also be a round trip: this is why N+1 hurts far more from Java than inside the server.

-- 5.5 Offset vs keyset ----------------------------------------------------------------
CREATE INDEX idx_created_id ON lab05.orders (created_at, id);
EXPLAIN ANALYZE SELECT id, created_at, total FROM lab05.orders ORDER BY created_at, id LIMIT 20 OFFSET 150000;
-- reads and discards 150,000 index entries + row lookups

SELECT created_at, id INTO @c, @i FROM lab05.orders ORDER BY created_at, id LIMIT 1 OFFSET 149999;   -- the cursor = last row of page 7,499

-- GOTCHA: MySQL does not turn a row-constructor inequality into an index range. This scans the index
-- from the start (rows=150020 in the actual numbers): no better than OFFSET.
EXPLAIN ANALYZE SELECT id, created_at, total FROM lab05.orders
WHERE (created_at, id) > (@c, @i) ORDER BY created_at, id LIMIT 20;

-- Expanded form: range scan that seeks straight to the cursor and reads 20 rows.
EXPLAIN ANALYZE SELECT id, created_at, total FROM lab05.orders
WHERE created_at > @c OR (created_at = @c AND id > @i) ORDER BY created_at, id LIMIT 20;

-- same rows either way:
SELECT (SELECT GROUP_CONCAT(id ORDER BY created_at, id) FROM (SELECT id, created_at FROM lab05.orders ORDER BY created_at, id LIMIT 20 OFFSET 150000) a)
     = (SELECT GROUP_CONCAT(id ORDER BY created_at, id) FROM (SELECT id, created_at FROM lab05.orders WHERE created_at > @c OR (created_at = @c AND id > @i) ORDER BY created_at, id LIMIT 20) b)
       AS same_page;

-- 5.6 Batch inserts -----------------------------------------------------------------
CREATE TABLE lab05.batch_target (id INT AUTO_INCREMENT PRIMARY KEY, payload VARCHAR(50) NOT NULL);
DROP PROCEDURE IF EXISTS lab05.insert_rows;
DELIMITER //
CREATE PROCEDURE lab05.insert_rows(IN n INT, IN one_tx BOOLEAN)
BEGIN
  DECLARE i INT DEFAULT 0;
  IF one_tx THEN START TRANSACTION; END IF;
  WHILE i < n DO
    INSERT INTO lab05.batch_target (payload) VALUES (CONCAT('row ', i));   -- autocommit: one commit (fsync) per row
    SET i = i + 1;
  END WHILE;
  IF one_tx THEN COMMIT; END IF;
END //
DELIMITER ;
SET @t = NOW(6); CALL lab05.insert_rows(5000, FALSE); SET @single = TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000;
SET @t = NOW(6); CALL lab05.insert_rows(5000, TRUE);  SET @one_tx = TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000;
SET SESSION cte_max_recursion_depth = 10000;
SET @t = NOW(6);
INSERT INTO lab05.batch_target (payload)
WITH RECURSIVE s(n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM s WHERE n < 4999) SELECT CONCAT('row ', n) FROM s;
SET @multi = TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000;
SELECT @single AS autocommit_each_ms, @one_tx AS one_transaction_ms, @multi AS one_multirow_statement_ms;

-- 5.7 Performance Schema and sys ------------------------------------------------------
CALL sys.ps_truncate_all_tables(FALSE);
SELECT COUNT(*) FROM lab05.orders WHERE total > 1000;                          -- full scan
SELECT COUNT(*) FROM lab05.orders WHERE customer_id = 7;                       -- index
SELECT c.country, SUM(o.total) FROM lab05.orders o JOIN customer c ON c.id = o.customer_id GROUP BY c.country;

SELECT LEFT(digest_text, 60) AS digest, count_star, ROUND(sum_timer_wait / 1e9, 1) AS total_ms,
       sum_rows_examined AS examined, sum_rows_sent AS sent, sum_no_index_used AS no_index
FROM performance_schema.events_statements_summary_by_digest
WHERE schema_name = 'shop' AND digest_text NOT LIKE '%performance_schema%'
ORDER BY sum_timer_wait DESC LIMIT 5;
SELECT LEFT(query, 60) AS query, exec_count, no_index_used_count, rows_examined_avg
FROM sys.statements_with_full_table_scans WHERE db = 'shop' LIMIT 5;
SELECT user, statements, statement_latency, current_connections, total_connections FROM sys.user_summary;

-- 5.8 Connections --------------------------------------------------------------------
SELECT @@max_connections AS max_connections, @@thread_cache_size AS thread_cache_size;
SELECT variable_name, variable_value FROM performance_schema.global_status
WHERE variable_name IN ('Threads_connected', 'Threads_running', 'Max_used_connections', 'Threads_created', 'Connections', 'Aborted_connects');
-- Threads_created close to Connections = threads are not reused: clients connect/disconnect per request.
-- The fix is an app-side connection pool (HikariCP, lab 08), not a bigger max_connections.
