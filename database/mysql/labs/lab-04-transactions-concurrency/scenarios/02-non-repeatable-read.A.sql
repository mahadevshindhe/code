-- Topics 40, 41, 44. A commits two updates while B is inside a transaction.
DO SLEEP(1);
UPDATE lab04.account SET balance = 500 WHERE id = 10;
SELECT 't=1 A: committed alice = 500' AS step;
DO SLEEP(2);
UPDATE lab04.account SET balance = 300 WHERE id = 10;
SELECT 't=3 A: committed alice = 300' AS step;
