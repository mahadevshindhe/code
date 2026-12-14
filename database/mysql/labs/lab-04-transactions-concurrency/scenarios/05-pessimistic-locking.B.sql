DO SLEEP(0.5);
CALL shop.try_sql('SELECT balance FROM lab04.account WHERE id = 10 FOR UPDATE NOWAIT');   -- 3572
START TRANSACTION;
SELECT 't=0.5 B SKIP LOCKED (expect 20, 30)' AS step, id FROM lab04.account FOR UPDATE SKIP LOCKED;
COMMIT;
START TRANSACTION;
SET @t = NOW(6);
SELECT 't=0.5 B FOR UPDATE: waits for A, then sees 900' AS step, balance FROM lab04.account WHERE id = 10 FOR UPDATE;
SELECT 'B waited (seconds)' AS step, ROUND(TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1e6, 1) AS waited;
COMMIT;
