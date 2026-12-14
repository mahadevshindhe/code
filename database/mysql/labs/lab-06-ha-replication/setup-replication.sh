#!/usr/bin/env bash
# Wires mysql-replica to mysql-source with GTID auto-positioning (topics 63, 64, 67).
set -euo pipefail
sql() { docker exec -i "$1" mysql -uroot -proot -N 2>&1 | grep -v "Using a password" || true; }

for c in mysql-source mysql-replica; do
  until [ "$(docker inspect -f '{{.State.Health.Status}}' $c)" = healthy ]; do sleep 2; done
done

sql mysql-source <<'SQL'
CREATE USER IF NOT EXISTS 'repl'@'%' IDENTIFIED BY 'replpass' REQUIRE SSL;
GRANT REPLICATION SLAVE ON *.* TO 'repl'@'%';
SQL

sql mysql-replica <<'SQL'
STOP REPLICA;
RESET REPLICA ALL;
RESET BINARY LOGS AND GTIDS;   -- fresh replica: start from an empty GTID set, take everything from the source
CHANGE REPLICATION SOURCE TO
  SOURCE_HOST = 'source', SOURCE_PORT = 3306,
  SOURCE_USER = 'repl', SOURCE_PASSWORD = 'replpass',
  SOURCE_AUTO_POSITION = 1, SOURCE_SSL = 1;
START REPLICA;
SET PERSIST read_only = ON;
SET PERSIST super_read_only = ON;   -- blocks even root: no errant transactions on the replica
SQL

sleep 3
docker exec mysql-replica mysql -uroot -proot -e "SHOW REPLICA STATUS\G" 2>/dev/null \
  | grep -E "Replica_IO_Running:|Replica_SQL_Running:|Seconds_Behind_Source|Last_(IO|SQL)_Error:|Executed_Gtid_Set"
