-- Lab 04 part 1 solutions (single session).
-- Run: docker compose exec -T mysql mysql -uroot -proot -t shop < lab-04-transactions-concurrency/solutions.sql
DROP DATABASE IF EXISTS lab04;
CREATE DATABASE lab04;
CREATE TABLE lab04.account (id INT PRIMARY KEY, owner VARCHAR(20) NOT NULL, balance DECIMAL(12,2) NOT NULL);
INSERT INTO lab04.account VALUES (10, 'alice', 1000), (20, 'bob', 1000);

-- 4.1 Lifecycle ---------------------------------------------------------------
SELECT @@autocommit AS autocommit;   -- 1: each statement is its own transaction

START TRANSACTION READ ONLY;
SELECT balance FROM lab04.account WHERE id = 10;
CALL shop.try_sql('UPDATE lab04.account SET balance = 0 WHERE id = 10');   -- 1792 read-only transaction
COMMIT;

START TRANSACTION;
SELECT balance FROM lab04.account WHERE id = 10;
SELECT trx_id, trx_state, trx_rows_modified, 'after a read: a large fake id, no real trx id yet' AS note
FROM information_schema.innodb_trx WHERE trx_mysql_thread_id = CONNECTION_ID();
UPDATE lab04.account SET balance = balance - 1 WHERE id = 10;
DO SLEEP(0.2);   -- information_schema.innodb_trx is a cache refreshed at most every 0.1 s
SELECT trx_id, trx_state, trx_rows_modified, 'after the first write: real trx id assigned' AS note
FROM information_schema.innodb_trx WHERE trx_mysql_thread_id = CONNECTION_ID();
ROLLBACK;

-- 4.2 An error does not abort the transaction ------------------------------------
START TRANSACTION;
UPDATE lab04.account SET balance = balance - 100 WHERE id = 10;
CALL shop.try_sql('INSERT INTO lab04.account VALUES (20, ''dup'', 1)');   -- 1062: only this statement fails
UPDATE lab04.account SET balance = balance + 100 WHERE id = 20;
COMMIT;
SELECT id, balance, 'both updates committed despite the error in between' AS note FROM lab04.account;
-- The app decides: on a failed step, ROLLBACK explicitly. (Spring does this when the exception propagates.)

-- 4.3 Isolation levels -------------------------------------------------------------
SELECT @@global.transaction_isolation AS global_level, @@session.transaction_isolation AS session_level;
SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED;
SELECT @@session.transaction_isolation AS session_now;
SET TRANSACTION ISOLATION LEVEL SERIALIZABLE;              -- next transaction only
START TRANSACTION;
SELECT COUNT(*) FROM lab04.account;                         -- under SERIALIZABLE this read takes shared locks
SELECT COUNT(*) AS shared_locks_taken FROM performance_schema.data_locks
WHERE object_schema = 'lab04' AND lock_mode LIKE 'S%';
COMMIT;
SET SESSION TRANSACTION ISOLATION LEVEL REPEATABLE READ;

-- 4.4 Snapshot read vs locking read in one RR transaction ---------------------------
-- A plain SELECT reads the MVCC snapshot and takes no row locks; FOR SHARE reads the latest
-- committed version and locks it. Seeing them return different values needs a second session:
-- scenario 03.
START TRANSACTION WITH CONSISTENT SNAPSHOT;
SELECT balance AS snapshot_read FROM lab04.account WHERE id = 10;
SELECT balance AS locking_read  FROM lab04.account WHERE id = 10 FOR SHARE;
SELECT lock_mode, lock_data FROM performance_schema.data_locks WHERE object_schema = 'lab04' AND lock_type = 'RECORD';
COMMIT;
