DO SLEEP(0.5);
SET SESSION lock_wait_timeout = 1;   -- always set this for migrations
CALL shop.try_sql('ALTER TABLE lab04.account ADD COLUMN note VARCHAR(20)');   -- 1205 after 1s
DO SLEEP(1.5);
CALL shop.try_sql('ALTER TABLE lab04.account ADD COLUMN note VARCHAR(20)');   -- OK once A committed
