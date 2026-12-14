DO SLEEP(0.3);
SELECT version FROM lab04.account WHERE id = 10 INTO @v;
SELECT 't=0.3 B read version' AS step, @v AS version;
DO SLEEP(1.2);
UPDATE lab04.account SET balance = balance - 200, version = version + 1 WHERE id = 10 AND version = @v;
SELECT 't=1.5 B update rows (expect 0: conflict)' AS step, ROW_COUNT() AS n;
SELECT version FROM lab04.account WHERE id = 10 INTO @v;   -- retry: re-read, re-apply
UPDATE lab04.account SET balance = balance - 200, version = version + 1 WHERE id = 10 AND version = @v;
SELECT 't=1.5 B retry rows (expect 1)' AS step, ROW_COUNT() AS n;
SELECT 'final (expect 700, version 2)' AS step, balance, version FROM lab04.account WHERE id = 10;
