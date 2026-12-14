SET SESSION innodb_lock_wait_timeout = 1;
DO SLEEP(0.5);
SELECT 'B while A holds RR next-key locks:' AS step;
CALL shop.try_sql('INSERT INTO lab04.account (id, owner, balance) VALUES (12, ''gap'', 1)');   -- 1205: gap (10,20) locked
CALL shop.try_sql('INSERT INTO lab04.account (id, owner, balance) VALUES (28, ''gap'', 1)');   -- 1205: gap (20,30) locked
CALL shop.try_sql('INSERT INTO lab04.account (id, owner, balance) VALUES (35, ''gap'', 1)');   -- OK: outside the locked range
DELETE FROM lab04.account WHERE id = 35;
DO SLEEP(2.5);
SELECT 'B while A holds RC record locks only:' AS step;
CALL shop.try_sql('INSERT INTO lab04.account (id, owner, balance) VALUES (12, ''gap'', 1)');   -- OK
CALL shop.try_sql('INSERT INTO lab04.account (id, owner, balance) VALUES (28, ''gap'', 1)');   -- OK
