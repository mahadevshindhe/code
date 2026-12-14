-- Topics 41, 43. A inserts a new matching row while B (RR) is counting.
DO SLEEP(1);
INSERT INTO lab04.account (id, owner, balance) VALUES (40, 'dave', 1000);
SELECT 't=1 A: committed new account 40' AS step;
