#!/usr/bin/env bash
# Lab 06 reference walkthrough. Runs every exercise in order against the lab-06 containers.
#   docker compose --profile pitr down -v && docker compose up -d && ./setup-replication.sh && ./solutions.sh
# Each section prints a header; compare the output with the comments.
set -euo pipefail
cd "$(dirname "$0")"
q() { docker exec -i "$1" mysql -uroot -proot -t 2>&1 | { grep -v "Using a password" || true; }; }   # q <container> <<SQL
h() { printf '\n========== %s ==========\n' "$*"; }

h "6.1 Replication status and GTIDs (topics 63, 64, 67)"
q mysql-replica <<'SQL'
SELECT service_state AS io_state FROM performance_schema.replication_connection_status;
SELECT worker_id, service_state, last_applied_transaction FROM performance_schema.replication_applier_status_by_worker;
SELECT @@server_uuid AS replica_uuid, @@global.gtid_executed AS replica_gtids, @@super_read_only AS super_read_only;
SQL
q mysql-source <<'SQL'
SELECT @@server_uuid AS source_uuid, @@global.gtid_executed AS source_gtids;
SQL

h "6.2 Writes flow source -> replica; replica rejects writes (topics 64, 68)"
q mysql-source <<'SQL'
CREATE DATABASE IF NOT EXISTS ha;
CREATE TABLE IF NOT EXISTS ha.heartbeat (id INT PRIMARY KEY, ts DATETIME(6) NOT NULL);
CREATE TABLE IF NOT EXISTS ha.orders (id INT AUTO_INCREMENT PRIMARY KEY, item VARCHAR(30) NOT NULL, created_at DATETIME(6) NOT NULL DEFAULT (NOW(6)));
REPLACE INTO ha.heartbeat VALUES (1, NOW(6));
INSERT INTO ha.orders (item) VALUES ('book'), ('pen');
SQL
sleep 1
q mysql-replica <<'SQL'
SELECT COUNT(*) AS orders_on_replica FROM ha.orders;
-- heartbeat lag (pt-heartbeat style): more honest than Seconds_Behind_Source
-- the heartbeat row was written ~1 s ago (the script slept), so lag = age - 1 s. pt-heartbeat rewrites it every second.
SELECT ROUND(TIMESTAMPDIFF(MICROSECOND, ts, NOW(6)) / 1e6, 3) AS heartbeat_age_s FROM ha.heartbeat WHERE id = 1;
SQL
q mysql-replica <<'SQL' || true
INSERT INTO ha.orders (item) VALUES ('errant');   -- ERROR 1290: --super-read-only
SQL

h "6.3 Semisynchronous replication and its silent fallback (topics 65, 66)"
q mysql-source <<'SQL'
SET GLOBAL rpl_semi_sync_source_enabled = ON;
SET GLOBAL rpl_semi_sync_source_timeout = 2000;     -- ms, then fall back to async
SQL
q mysql-replica <<'SQL'
SET GLOBAL rpl_semi_sync_replica_enabled = ON;
STOP REPLICA IO_THREAD; START REPLICA IO_THREAD;    -- the receiver re-registers as semisync
SQL
sleep 1
q mysql-source <<'SQL'
SELECT variable_name, variable_value FROM performance_schema.global_status
WHERE variable_name IN ('Rpl_semi_sync_source_status', 'Rpl_semi_sync_source_clients');
SET @t = NOW(6); INSERT INTO ha.orders (item) VALUES ('semisync ok');
SELECT ROUND(TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000, 1) AS commit_ms_with_ack;
SQL
q mysql-replica <<'SQL'
STOP REPLICA IO_THREAD;                             -- simulate the replica going away
SQL
q mysql-source <<'SQL'
SET @t = NOW(6); INSERT INTO ha.orders (item) VALUES ('waits for timeout');
SELECT ROUND(TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000, 1) AS commit_ms_no_replica;   -- ~2000
SELECT variable_value AS semisync_status_now FROM performance_schema.global_status
WHERE variable_name = 'Rpl_semi_sync_source_status';                                       -- OFF: async!
SQL
q mysql-replica <<'SQL'
START REPLICA IO_THREAD;
SQL
sleep 2
q mysql-source <<'SQL'
INSERT INTO ha.orders (item) VALUES ('after reconnect');
SELECT variable_value AS semisync_status_after_reconnect FROM performance_schema.global_status
WHERE variable_name = 'Rpl_semi_sync_source_status';                                       -- ON again
SQL

h "6.4 Read-your-writes on a replica with GTIDs (topic 68)"
gtid=$(docker exec mysql-source mysql -uroot -proot -N -e "INSERT INTO ha.orders (item) VALUES ('my write'); SELECT @@global.gtid_executed;" 2>/dev/null)
echo "GTID set after the write: $gtid"
q mysql-replica <<SQL
SELECT WAIT_FOR_EXECUTED_GTID_SET('$gtid', 5) AS waited_0_means_ok;
SELECT item FROM ha.orders WHERE item = 'my write';
SQL

h "6.5 Backup + point-in-time recovery through replication (topics 73, 74)"
mkdir -p backup
docker exec mysql-source mysqldump -uroot -proot --single-transaction --set-gtid-purged=ON --databases ha \
  > backup/ha-backup.sql 2>/dev/null
echo "backup taken: backup/ha-backup.sql (its header sets GTID_PURGED = everything it contains)"
q mysql-source <<'SQL'
INSERT INTO ha.orders (item) VALUES ('after backup 1'), ('after backup 2');
DROP TABLE ha.orders;                                            -- the accident
CREATE TABLE ha.orders (id INT AUTO_INCREMENT PRIMARY KEY, item VARCHAR(30) NOT NULL, created_at DATETIME(6) NOT NULL DEFAULT (NOW(6)));
INSERT INTO ha.orders (item) VALUES ('after the accident');      -- the app keeps writing
SQL
# find the GTID of the DROP: the Gtid event just before the DROP statement in the binlog
binlog=$(docker exec mysql-source mysql -uroot -proot -N -e "SHOW BINARY LOG STATUS" 2>/dev/null | cut -f1)
drop_gtid=$(docker exec mysql-source mysql -uroot -proot -N -e "SHOW BINLOG EVENTS IN '$binlog'" 2>/dev/null \
  | awk -F'\t' '/GTID_NEXT/ {g=$6} /DROP TABLE .*orders/ {print g; exit}' | sed -E "s/.*'(.*)'.*/\1/")
echo "binlog=$binlog  DROP TABLE GTID=$drop_gtid"

docker compose --profile pitr up -d recovery 2>&1 | tail -1
until [ "$(docker inspect -f '{{.State.Health.Status}}' mysql-recovery)" = healthy ]; do sleep 2; done
q mysql-recovery <<'SQL'
RESET BINARY LOGS AND GTIDS;    -- empty GTID state so the dump can set gtid_purged
SQL
docker exec -i mysql-recovery mysql -uroot -proot < backup/ha-backup.sql 2>&1 | grep -v "Using a password" || true
q mysql-recovery <<SQL
SELECT COUNT(*) AS rows_from_backup FROM ha.orders;
CHANGE REPLICATION SOURCE TO SOURCE_HOST = 'source', SOURCE_USER = 'repl', SOURCE_PASSWORD = 'replpass',
  SOURCE_AUTO_POSITION = 1, SOURCE_SSL = 1;
START REPLICA UNTIL SQL_BEFORE_GTIDS = '$drop_gtid';   -- replay the binlog up to, not including, the DROP
SQL
sleep 4
q mysql-recovery <<'SQL'
SELECT item FROM ha.orders ORDER BY id;   -- backup rows + 'after backup 1/2', no accident
SELECT service_state FROM performance_schema.replication_applier_status;   -- applier stopped at the UNTIL point
STOP REPLICA;
SQL
echo "Restore just the lost rows to production (as a side table, then the app/DBA merges):"
docker exec mysql-recovery sh -c "mysqldump -uroot -proot --set-gtid-purged=OFF ha orders" 2>/dev/null \
  | sed 's/`orders`/`orders_recovered`/g' | docker exec -i mysql-source mysql -uroot -proot ha 2>&1 | grep -v "Using a password" || true
q mysql-source <<'SQL'
SELECT (SELECT COUNT(*) FROM ha.orders) AS live_rows, (SELECT COUNT(*) FROM ha.orders_recovered) AS recovered_rows;
SQL

h "6.6 Failover: promote the replica (topic 72)"
docker stop mysql-source >/dev/null && echo "source stopped (simulated crash)"
q mysql-replica <<'SQL'
STOP REPLICA;
RESET REPLICA ALL;                      -- forget the old source
SET PERSIST super_read_only = OFF;
SET PERSIST read_only = OFF;
INSERT INTO ha.orders (item) VALUES ('written on the new primary');
SELECT @@global.gtid_executed AS new_primary_gtids;
SQL
echo "Rejoin the old source as a replica of the new primary (GTID auto-position: no file/offset needed)"
docker start mysql-source >/dev/null
until [ "$(docker inspect -f '{{.State.Health.Status}}' mysql-source)" = healthy ]; do sleep 2; done
q mysql-source <<'SQL'
SET GLOBAL rpl_semi_sync_source_enabled = OFF;
CHANGE REPLICATION SOURCE TO SOURCE_HOST = 'replica', SOURCE_USER = 'repl', SOURCE_PASSWORD = 'replpass',
  SOURCE_AUTO_POSITION = 1, SOURCE_SSL = 1;
START REPLICA;
SET PERSIST super_read_only = ON;
SQL
sleep 3
q mysql-source <<'SQL'
SELECT service_state FROM performance_schema.replication_connection_status;
SELECT item FROM ha.orders WHERE item = 'written on the new primary';
SQL
echo "Roles are now swapped: mysql-replica is the primary. Re-run setup from scratch to reset:"
echo "  docker compose --profile pitr down -v && docker compose up -d && ./setup-replication.sh"

h "6.7 Partitioning (topics 75, 76) - on the new primary"
q mysql-replica <<'SQL'
CREATE TABLE ha.event_log (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  created_at DATETIME NOT NULL,
  payload VARCHAR(50),
  PRIMARY KEY (id, created_at)          -- the partition column must be in every unique key
) PARTITION BY RANGE COLUMNS (created_at) (
  PARTITION p2026_10 VALUES LESS THAN ('2026-11-01'),
  PARTITION p2026_11 VALUES LESS THAN ('2026-12-01'),
  PARTITION p2026_12 VALUES LESS THAN ('2027-01-01'),
  PARTITION pmax     VALUES LESS THAN (MAXVALUE)
);
INSERT INTO ha.event_log (created_at, payload) VALUES
 ('2026-10-15', 'oct'), ('2026-11-15', 'nov'), ('2026-12-15', 'dec'), ('2027-01-15', 'jan');
EXPLAIN SELECT * FROM ha.event_log WHERE created_at >= '2026-12-01' AND created_at < '2027-01-01';  -- partitions: p2026_12
SELECT partition_name, table_rows FROM information_schema.partitions WHERE table_schema = 'ha' AND table_name = 'event_log';
ALTER TABLE ha.event_log DROP PARTITION p2026_10;    -- retention: instant, no row-by-row DELETE
ALTER TABLE ha.event_log REORGANIZE PARTITION pmax INTO (
  PARTITION p2027_01 VALUES LESS THAN ('2027-02-01'), PARTITION pmax VALUES LESS THAN (MAXVALUE));
ANALYZE TABLE ha.event_log;   -- REORGANIZE resets the row estimates
SELECT partition_name, table_rows FROM information_schema.partitions WHERE table_schema = 'ha' AND table_name = 'event_log';
SQL
q mysql-replica <<'SQL' || true
CREATE TABLE ha.part_fk (id INT, created_at DATE, cust INT, PRIMARY KEY (id, created_at),
  FOREIGN KEY (cust) REFERENCES ha.orders(id)) PARTITION BY RANGE COLUMNS (created_at) (PARTITION p VALUES LESS THAN (MAXVALUE));
-- ERROR 1506: foreign keys are not supported on partitioned tables
SQL

h "6.8 Sharding by directory + hash (topic 77) - two schemas stand in for two servers"
q mysql-replica <<'SQL'
CREATE DATABASE IF NOT EXISTS shard_0; CREATE DATABASE IF NOT EXISTS shard_1; CREATE DATABASE IF NOT EXISTS shard_dir;
CREATE TABLE IF NOT EXISTS shard_0.customer_order (customer_id BIGINT, order_id BIGINT, total DECIMAL(10,2), PRIMARY KEY (customer_id, order_id));
CREATE TABLE IF NOT EXISTS shard_1.customer_order LIKE shard_0.customer_order;
-- directory: 16 virtual buckets -> physical shard; moving a bucket = copy rows + flip one row here
CREATE TABLE IF NOT EXISTS shard_dir.bucket (bucket INT PRIMARY KEY, shard VARCHAR(10) NOT NULL);
REPLACE INTO shard_dir.bucket
WITH RECURSIVE b(n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM b WHERE n < 15) SELECT n, IF(n < 8, 'shard_0', 'shard_1') FROM b;
-- the router (normally in the app / ShardingSphere / Vitess): bucket = CRC32(customer_id) % 16
SELECT c.id AS customer_id, CRC32(c.id) % 16 AS bucket, d.shard
FROM (SELECT 101 AS id UNION SELECT 102 UNION SELECT 103 UNION SELECT 104) c
JOIN shard_dir.bucket d ON d.bucket = CRC32(c.id) % 16;
SQL
echo "A query by customer_id hits one shard; a query without it must fan out to all shards (UNION ALL / scatter-gather)."
