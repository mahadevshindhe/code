-- Topics 45, 46. A locks alice's row; B tries NOWAIT, SKIP LOCKED, then waits.
START TRANSACTION;
SELECT 't=0 A locked alice FOR UPDATE' AS step, balance FROM lab04.account WHERE id = 10 FOR UPDATE;
DO SLEEP(1.5);
SELECT 't=1.5 A sees B waiting' AS step, waiting_query, blocking_pid, wait_age FROM sys.innodb_lock_waits;
SELECT 't=1.5 all lab04 locks (B''s is WAITING)' AS step, object_name, index_name, lock_type, lock_mode, lock_status, lock_data
FROM performance_schema.data_locks WHERE object_schema = 'lab04';
DO SLEEP(1);
UPDATE lab04.account SET balance = balance - 100 WHERE id = 10;
COMMIT;
SELECT 't=2.5 A committed (alice = 900), B is released' AS step;
