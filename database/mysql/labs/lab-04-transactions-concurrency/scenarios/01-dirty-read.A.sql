-- Topics 39, 43. A changes a balance but never commits.
START TRANSACTION;
UPDATE lab04.account SET balance = 0 WHERE id = 10;
SELECT 't=0 A: alice set to 0, NOT committed' AS step;
DO SLEEP(2);
ROLLBACK;
SELECT 't=2 A: rolled back, alice is 1000 again' AS step;
