#!/usr/bin/env bash
# InnoDB Cluster walkthrough (topics 69-72). Needs: docker compose up -d && ./setup-cluster.sh
#   && docker compose --profile router up -d router
# Clients connect through Router (ic-router), from inside node3, which stays up the whole time.
set -euo pipefail
cd "$(dirname "$0")"
via() { docker exec -i ic-node3 mysql -h router -P "$1" -uroot -proot -t 2>&1 | { grep -v "Using a password" || true; }; }
shell() { docker exec -e LC_ALL=C ic-node3 mysqlsh --no-wizard --js --uri root:root@node3:3306 -e "$1" 2>&1 \
          | grep -vE "Using a password|LC_ALL|^$" || true; }
h() { printf '\n========== %s ==========\n' "$*"; }
status='const s = dba.getCluster().status().defaultReplicaSet;
for (const [k, v] of Object.entries(s.topology)) print(k + "  " + v.memberRole + "  " + v.status + "\n");
print("cluster status: " + s.status + "\n");'

h "1. Group membership (topic 69)"
via 6446 <<'SQL'
SELECT member_host, member_state, member_role FROM performance_schema.replication_group_members ORDER BY member_host;
SQL

h "2. Router ports (topic 71): 6446 -> primary, 6447 -> secondaries (round robin)"
via 6446 <<<"SELECT @@hostname AS rw_port_6446_goes_to;"
for i in 1 2 3 4; do via 6447 <<<"SELECT @@hostname AS ro_port_6447_goes_to;" | sed -n 4p; done

h "3. Writes on the primary replicate to all members; secondaries refuse writes"
via 6446 <<'SQL'
CREATE DATABASE IF NOT EXISTS ic;
CREATE TABLE IF NOT EXISTS ic.t (id INT AUTO_INCREMENT PRIMARY KEY, note VARCHAR(40));   -- GR requires a PK
INSERT INTO ic.t (note) VALUES ('written via router 6446');
SQL
via 6447 <<<"SELECT @@hostname AS read_from, COUNT(*) AS rows_seen FROM ic.t;"
via 6447 <<<"INSERT INTO ic.t (note) VALUES ('nope');" || true    # ERROR 1290 super-read-only

h "4. Read/write splitting port 6450 (Router 8.2+)"
via 6450 <<'SQL'
SELECT @@hostname AS plain_select_goes_to;
START TRANSACTION;
SELECT @@hostname AS inside_read_write_transaction;
INSERT INTO ic.t (note) VALUES ('via 6450');
COMMIT;
SQL

h "5. Automatic failover (topic 72): kill the primary"
primary=$(via 6446 <<<"SELECT @@hostname;" | sed -n 4p | tr -d '| ')
echo "stopping primary: $primary"
docker stop "ic-$primary" >/dev/null
sleep 12
shell "$status"
via 6446 <<<"SELECT @@hostname AS new_primary_via_6446; INSERT INTO ic.t (note) VALUES ('after failover');"

h "6. The old primary comes back and rejoins as a secondary"
docker start "ic-$primary" >/dev/null
until [ "$(docker inspect -f '{{.State.Health.Status}}' "ic-$primary")" = healthy ]; do sleep 2; done
sleep 10
shell "$status"

h "7. Planned switchover back to $primary"
shell "dba.getCluster().setPrimaryInstance('$primary:3306');" | tail -2
via 6446 <<<"SELECT @@hostname AS primary_after_switchover, (SELECT COUNT(*) FROM ic.t) AS rows_total;"
