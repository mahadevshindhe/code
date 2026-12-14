DO SLEEP(0.3);
START TRANSACTION;
UPDATE lab04.account SET balance = balance - 1 WHERE id = 20;
SELECT 't=0.3 B locked 20' AS step;
DO SLEEP(1.2);
CALL shop.try_sql('UPDATE lab04.account SET balance = balance + 1 WHERE id = 10');
COMMIT;
SELECT 'B done. One of A/B got 1213 and was rolled back: the app must retry it' AS step;
SELECT 'deadlocks so far' AS step, count AS n FROM information_schema.innodb_metrics WHERE name = 'lock_deadlocks';
