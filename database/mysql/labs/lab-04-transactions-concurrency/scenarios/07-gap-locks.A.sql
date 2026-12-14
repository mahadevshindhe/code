-- Topic 48. Range locking read at RR takes next-key locks; at RC only record locks.
SET SESSION TRANSACTION ISOLATION LEVEL REPEATABLE READ;
START TRANSACTION;
SELECT 't=0 A RR: FOR UPDATE on id BETWEEN 15 AND 25' AS step, id FROM lab04.account WHERE id BETWEEN 15 AND 25 FOR UPDATE;
SELECT 't=0 A RR locks' AS step, index_name, lock_mode, lock_data FROM performance_schema.data_locks
WHERE object_schema = 'lab04' AND lock_type = 'RECORD';
DO SLEEP(4.5);
ROLLBACK;
SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED;
START TRANSACTION;
SELECT 't=4.5 A RC: same query' AS step, id FROM lab04.account WHERE id BETWEEN 15 AND 25 FOR UPDATE;
SELECT 't=4.5 A RC locks' AS step, index_name, lock_mode, lock_data FROM performance_schema.data_locks
WHERE object_schema = 'lab04' AND lock_type = 'RECORD';
DO SLEEP(3);
ROLLBACK;
