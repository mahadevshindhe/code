-- Topic 46. An open transaction holds a metadata lock; ALTER TABLE waits (and would block everyone behind it).
START TRANSACTION;
SELECT 't=0 A read account inside an open transaction' AS step, COUNT(*) AS n FROM lab04.account;
DO SLEEP(2.5);
COMMIT;
SELECT 't=2.5 A committed: MDL released' AS step;
