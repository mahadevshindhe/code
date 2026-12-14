#!/usr/bin/env bash
# Lab 07 reference walkthrough (topics 78-89) against the main lab container (mysql-lab).
#   cd labs && docker compose up -d && lab-07-security-operations/solutions.sh
# Re-runnable: it drops and recreates its users, roles and the lab07 schema.
set -uo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash on Windows: do not rewrite container paths like /var/lib/mysql
root() { docker exec -i mysql-lab mysql -uroot -proot -t 2>&1 | { grep -v "Using a password" || true; }; }
# as <user> <password> [extra mysql options...] <<SQL   - connects over TCP like an application would
as() { local u=$1 p=$2; shift 2; docker exec -i mysql-lab mysql -h127.0.0.1 -u"$u" -p"$p" -t "$@" 2>&1 | { grep -v "Using a password" || true; }; }
h() { printf '\n========== %s ==========\n' "$*"; }

root <<'SQL'
DROP DATABASE IF EXISTS lab07;
DROP DATABASE IF EXISTS lab07_restore;
CREATE DATABASE lab07;
DROP USER IF EXISTS 'shop_app'@'%', 'shop_migrator'@'%', 'shop_reporting'@'%', 'ops'@'10.20.%', 'victim'@'%', 'exporter'@'%';
DROP ROLE IF EXISTS 'app_read', 'app_write', 'app_ddl';
SET GLOBAL require_secure_transport = OFF;
SQL

h "7.1 Users, roles, least privilege (topics 78, 79, 80)"
root <<'SQL'
CREATE ROLE 'app_read', 'app_write', 'app_ddl';
GRANT SELECT ON shop.* TO 'app_read';
GRANT INSERT, UPDATE, DELETE ON shop.* TO 'app_write';
GRANT CREATE, ALTER, DROP, INDEX, REFERENCES ON shop.* TO 'app_ddl';

CREATE USER 'shop_app'@'%'      IDENTIFIED BY 'App#Pass1' REQUIRE SSL WITH MAX_USER_CONNECTIONS 50;
CREATE USER 'shop_migrator'@'%' IDENTIFIED BY 'Mig#Pass1' REQUIRE SSL;
CREATE USER 'shop_reporting'@'%' IDENTIFIED BY 'Rep#Pass1';
CREATE USER 'ops'@'10.20.%'     IDENTIFIED BY 'Ops#Pass1';            -- only from the ops subnet
GRANT 'app_read', 'app_write' TO 'shop_app'@'%';
GRANT 'app_read', 'app_write', 'app_ddl' TO 'shop_migrator'@'%';
SET DEFAULT ROLE ALL TO 'shop_app'@'%', 'shop_migrator'@'%';
-- reporting: column-level grant hides customer.email
GRANT SELECT (id, full_name, country) ON shop.customer TO 'shop_reporting'@'%';
GRANT SELECT ON shop.orders TO 'shop_reporting'@'%';
SHOW GRANTS FOR 'shop_app'@'%' USING 'app_read', 'app_write';
SQL
echo "-- shop_app: DML works, DDL is denied"
as shop_app 'App#Pass1' <<'SQL'
SELECT COUNT(*) AS app_can_read FROM shop.orders;
UPDATE shop.account SET balance = balance WHERE id = 1;
SELECT 'app can update' AS ok;
DROP TABLE shop.account;   -- ERROR 1142
SQL
echo "-- shop_reporting: allowed columns only"
as shop_reporting 'Rep#Pass1' <<'SQL'
SELECT id, full_name, country FROM shop.customer LIMIT 2;
SELECT email FROM shop.customer LIMIT 1;   -- ERROR 1143 column denied
SQL
echo "-- ops@'10.20.%' from 127.0.0.1 is a different (non-existent) account:"
as ops 'Ops#Pass1' <<<"SELECT 1;"          # ERROR 1045
root <<'SQL'
-- who holds dangerous global privileges? (review this list regularly)
SELECT grantee, GROUP_CONCAT(privilege_type ORDER BY privilege_type) AS privileges
FROM information_schema.user_privileges
WHERE privilege_type IN ('SUPER', 'FILE', 'PROCESS', 'SHUTDOWN', 'CREATE USER', 'GRANT OPTION', 'SYSTEM_USER')
GROUP BY grantee;
SQL

h "7.2 Brute-force protection: FAILED_LOGIN_ATTEMPTS (topic 78)"
root <<<"CREATE USER 'victim'@'%' IDENTIFIED BY 'Right#Pass1' FAILED_LOGIN_ATTEMPTS 3 PASSWORD_LOCK_TIME 1;"
for i in 1 2 3; do as victim 'wrong' <<<"SELECT 1;" | tail -1; done
as victim 'Right#Pass1' <<<"SELECT 1;" | tail -1     # ERROR 3955: locked even with the right password
root <<<"ALTER USER 'victim'@'%' ACCOUNT UNLOCK;"
as victim 'Right#Pass1' <<<"SELECT 'unlocked by an admin' AS ok;"

h "7.3 TLS (topic 81)"
as shop_app 'App#Pass1' <<'SQL'
SELECT variable_name, variable_value FROM performance_schema.session_status
WHERE variable_name IN ('Ssl_version', 'Ssl_cipher');
SQL
echo "-- shop_app REQUIRE SSL, connecting without TLS:"
as shop_app 'App#Pass1' --ssl-mode=DISABLED <<<"SELECT 1;"       # ERROR 1045
root <<'SQL'
SELECT variable_name, variable_value FROM performance_schema.global_status
WHERE variable_name IN ('Current_tls_version', 'Ssl_server_not_after');
SET GLOBAL require_secure_transport = ON;     -- now every TCP client must use TLS
SQL
echo "-- require_secure_transport=ON, reporting user without TLS:"
as shop_reporting 'Rep#Pass1' --ssl-mode=DISABLED <<<"SELECT 1;"  # ERROR 3159
root <<'SQL'
ALTER INSTANCE RELOAD TLS;                    -- pick up rotated certificates without a restart
SET GLOBAL require_secure_transport = OFF;    -- back to the lab default
SQL

h "7.4 Encryption at rest (topic 82)"
root <<'SQL'
SELECT status_key, status_value FROM performance_schema.keyring_component_status WHERE status_key IN ('Component_name', 'Component_status');
CREATE TABLE lab07.secret (id INT PRIMARY KEY, note VARCHAR(100));
INSERT INTO lab07.secret VALUES (1, 'TOP-SECRET-MARKER-42');
FLUSH TABLES lab07.secret FOR EXPORT;   -- forces the dirty pages to the .ibd file
UNLOCK TABLES;
SQL
echo "plaintext marker found in .ibd file: $(docker exec mysql-lab grep -ac 'TOP-SECRET-MARKER-42' /var/lib/mysql/lab07/secret.ibd)"
binlog=$(docker exec mysql-lab mysql -uroot -proot -N -e "SHOW BINARY LOG STATUS" 2>/dev/null | cut -f1)
echo "...and in the binlog (row images): $(docker exec mysql-lab grep -ac 'TOP-SECRET-MARKER-42' /var/lib/mysql/$binlog)"
root <<'SQL'
ALTER TABLE lab07.secret ENCRYPTION = 'Y';   -- rebuilds the tablespace encrypted
FLUSH TABLES lab07.secret FOR EXPORT; UNLOCK TABLES;
SELECT name, encryption FROM information_schema.innodb_tablespaces WHERE name = 'lab07/secret';
ALTER INSTANCE ROTATE INNODB MASTER KEY;
SQL
echo "plaintext marker in .ibd after ENCRYPTION='Y': $(docker exec mysql-lab grep -ac 'TOP-SECRET-MARKER-42' /var/lib/mysql/lab07/secret.ibd)"
echo "=> table encryption does not cover the binlog, redo or undo: also set binlog_encryption, innodb_redo_log_encrypt, innodb_undo_log_encrypt"

h "7.5 Password rotation without downtime: dual passwords (topic 83)"
root <<<"ALTER USER 'shop_app'@'%' IDENTIFIED BY 'App#Pass2' RETAIN CURRENT PASSWORD;"
as shop_app 'App#Pass1' <<<"SELECT 'old password still works (pods not yet rolled)' AS step;"
as shop_app 'App#Pass2' <<<"SELECT 'new password works' AS step;"
root <<<"ALTER USER 'shop_app'@'%' DISCARD OLD PASSWORD;"
as shop_app 'App#Pass1' <<<"SELECT 1;"   # ERROR 1045 after the discard

h "7.6 Auditing in Community Edition (topic 84)"
root <<'SQL'
SET GLOBAL log_output = 'TABLE';
SET GLOBAL general_log = ON;                 -- heavy: short windows only, never permanently in production
SET GLOBAL log_error_verbosity = 3;          -- failed logins go to the error log
SQL
as shop_app 'App#Pass2' <<<"SELECT COUNT(*) FROM shop.customer WHERE country = 'DE';" >/dev/null
as shop_app 'bad-password' <<<"SELECT 1;" >/dev/null
root <<'SQL'
SET GLOBAL general_log = OFF;
SELECT event_time, LEFT(user_host, 30) AS user_host, command_type, LEFT(argument, 60) AS argument
FROM mysql.general_log WHERE user_host LIKE 'shop_app%' AND command_type IN ('Connect', 'Query') ORDER BY event_time;
TRUNCATE mysql.general_log;
SET GLOBAL log_output = 'FILE';
-- per-account activity is always available in Performance Schema
SELECT user, host, current_connections, total_connections FROM performance_schema.accounts WHERE user LIKE 'shop_%';
SQL
echo "-- failed logins in the error log:"
docker logs mysql-lab 2>&1 | grep "Access denied for user 'shop_app'" | tail -2
echo "(Enterprise Audit / Percona audit_log_filter give filtered, tamper-evident audit logs: ship them to a SIEM.)"

h "7.7 Backup timing -> RTO, binlog retention -> RPO (topics 85, 86)"
root <<<"SELECT @@binlog_expire_logs_seconds / 86400 AS binlog_retention_days;"
t0=$(date +%s%N)
docker exec mysql-lab sh -c 'mysqldump -uroot -proot --single-transaction --set-gtid-purged=OFF shop > /var/lib/mysql/shop-backup.sql' 2>/dev/null
t1=$(date +%s%N)
root <<<"CREATE DATABASE lab07_restore;"
docker exec mysql-lab sh -c 'mysql -uroot -proot lab07_restore < /var/lib/mysql/shop-backup.sql' 2>/dev/null
t2=$(date +%s%N)
docker exec mysql-lab rm -f /var/lib/mysql/shop-backup.sql
echo "dump: $(( (t1 - t0) / 1000000 )) ms, restore: $(( (t2 - t1) / 1000000 )) ms for ~100 MB. RTO includes restore + binlog replay + app cut-over."
root <<'SQL'
SELECT (SELECT COUNT(*) FROM shop.orders) AS prod_orders, (SELECT COUNT(*) FROM lab07_restore.orders) AS restored_orders;
DROP DATABASE lab07_restore;
SQL

h "7.8 Upgrade readiness (topic 87)"
root <<'SQL'
SELECT user, host, plugin FROM mysql.user WHERE plugin NOT IN ('caching_sha2_password', 'auth_socket');   -- legacy auth users block 8.4/9.x
SQL
root <<<"CREATE USER 'legacy'@'%' IDENTIFIED WITH mysql_native_password BY 'x';"   # ERROR 1524: disabled by default in 8.4

h "7.9 Schema evolution: online DDL (topic 88)"
root <<'SQL'
CREATE TABLE lab07.orders LIKE shop.orders;
INSERT INTO lab07.orders SELECT * FROM shop.orders;
SET SESSION lock_wait_timeout = 5;
SET @t = NOW(6); ALTER TABLE lab07.orders ADD COLUMN channel VARCHAR(20) NULL, ALGORITHM = INSTANT;
SELECT ROUND(TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000, 1) AS instant_add_column_ms;
SET @t = NOW(6); ALTER TABLE lab07.orders ADD INDEX idx_channel (channel), ALGORITHM = INPLACE, LOCK = NONE;
SELECT ROUND(TIMESTAMPDIFF(MICROSECOND, @t, NOW(6)) / 1000, 1) AS inplace_add_index_ms;
SQL
root <<<"ALTER TABLE lab07.orders MODIFY total DECIMAL(14,2) NOT NULL DEFAULT 0, ALGORITHM = INSTANT;"   # ERROR 1846: needs COPY
root <<'SQL'
-- expand / contract rename full_name -> display_name (each step is a separate release)
CREATE TABLE lab07.customer LIKE shop.customer;
INSERT INTO lab07.customer SELECT * FROM shop.customer;
ALTER TABLE lab07.customer ADD COLUMN display_name VARCHAR(120) NULL, ALGORITHM = INSTANT;    -- 1 expand
-- 2 app v2 writes both columns; 3 backfill in chunks:
UPDATE lab07.customer SET display_name = full_name WHERE display_name IS NULL AND id BETWEEN 1 AND 5000;
UPDATE lab07.customer SET display_name = full_name WHERE display_name IS NULL AND id BETWEEN 5001 AND 10000;
UPDATE lab07.customer SET display_name = full_name WHERE display_name IS NULL;
SELECT COUNT(*) AS not_backfilled FROM lab07.customer WHERE display_name IS NULL;
-- 4 app v3 reads display_name; 5 contract, once no running version uses full_name:
ALTER TABLE lab07.customer DROP COLUMN full_name, ALGORITHM = INSTANT;
ALTER TABLE lab07.customer MODIFY display_name VARCHAR(120) NOT NULL;    -- tightening needs a rebuild (INPLACE)
SQL

h "7.10 Monitoring: health checks and a least-privilege exporter user (topic 89)"
root <<'SQL'
CREATE USER 'exporter'@'%' IDENTIFIED BY 'Exp#Pass1' WITH MAX_USER_CONNECTIONS 3;
GRANT PROCESS, REPLICATION CLIENT, SELECT ON *.* TO 'exporter'@'%';   -- what prometheus mysqld_exporter needs

SELECT 'connections used %' AS metric,
       ROUND(100 * (SELECT variable_value FROM performance_schema.global_status WHERE variable_name = 'Threads_connected') / @@max_connections, 1) AS value,
       'warn > 80' AS rule
UNION ALL SELECT 'threads running', (SELECT variable_value FROM performance_schema.global_status WHERE variable_name = 'Threads_running'), 'warn > 2 x cores'
UNION ALL SELECT 'oldest transaction s', COALESCE((SELECT MAX(TIMESTAMPDIFF(SECOND, trx_started, NOW())) FROM information_schema.innodb_trx), 0), 'warn > 60'
UNION ALL SELECT 'history list length', (SELECT count FROM information_schema.innodb_metrics WHERE name = 'trx_rseg_history_len'), 'warn > 1e6'
UNION ALL SELECT 'buffer pool hit %', ROUND(100 * (1 - (SELECT variable_value FROM performance_schema.global_status WHERE variable_name = 'Innodb_buffer_pool_reads')
                                     / (SELECT variable_value FROM performance_schema.global_status WHERE variable_name = 'Innodb_buffer_pool_read_requests')), 2), 'warn < 99'
UNION ALL SELECT 'deadlocks total', (SELECT count FROM information_schema.innodb_metrics WHERE name = 'lock_deadlocks'), 'alert on rate'
UNION ALL SELECT 'slow queries total', (SELECT variable_value FROM performance_schema.global_status WHERE variable_name = 'Slow_queries'), 'alert on rate'
UNION ALL SELECT 'data MB (all schemas)', ROUND(SUM(data_length + index_length) / 1024 / 1024), 'forecast growth'
  FROM information_schema.tables WHERE table_schema NOT IN ('mysql', 'sys', 'performance_schema', 'information_schema');
SQL
echo
echo "done. Clean up: DROP DATABASE lab07; and the users/roles at the top of this script."
