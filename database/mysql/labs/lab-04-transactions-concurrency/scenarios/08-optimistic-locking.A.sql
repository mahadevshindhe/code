-- Topic 45 (and 100 in Java). Version check: the second writer updates 0 rows and must retry.
SELECT version FROM lab04.account WHERE id = 10 INTO @v;
SELECT 't=0 A read version' AS step, @v AS version;
DO SLEEP(1);
UPDATE lab04.account SET balance = balance - 100, version = version + 1 WHERE id = 10 AND version = @v;
SELECT 't=1 A update rows (expect 1)' AS step, ROW_COUNT() AS n;
