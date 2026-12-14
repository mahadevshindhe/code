-- Topics 41, 43, 45. Read-modify-write in the app loses an update even at REPEATABLE READ.
START TRANSACTION;
SELECT balance FROM lab04.account WHERE id = 10 INTO @b;
SELECT 't=0 A read balance' AS step, @b AS balance;
DO SLEEP(1.5);
UPDATE lab04.account SET balance = @b - 100 WHERE id = 10;
COMMIT;
SELECT 't=1.5 A wrote balance - 100 from its stale read' AS step;
DO SLEEP(1.5);
-- Fix: let the database do the arithmetic (atomic UPDATE)
UPDATE lab04.account SET balance = 1000 WHERE id = 10;
UPDATE lab04.account SET balance = balance - 100 WHERE id = 10;
SELECT 't=3 A atomic: balance = balance - 100' AS step;
