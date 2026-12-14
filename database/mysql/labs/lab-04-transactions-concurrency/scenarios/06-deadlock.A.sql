-- Topic 47. A locks 10 then 20; B locks 20 then 10. InnoDB detects the cycle and rolls one back (1213).
START TRANSACTION;
UPDATE lab04.account SET balance = balance - 1 WHERE id = 10;
SELECT 't=0 A locked 10' AS step;
DO SLEEP(1);
CALL shop.try_sql('UPDATE lab04.account SET balance = balance + 1 WHERE id = 20');
COMMIT;
SELECT 'A done' AS step;
