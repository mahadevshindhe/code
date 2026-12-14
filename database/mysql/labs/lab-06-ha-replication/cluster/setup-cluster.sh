#!/usr/bin/env bash
# Creates the InnoDB Cluster with MySQL Shell's AdminAPI (dba.*), run inside node1.
set -euo pipefail
for c in ic-node1 ic-node2 ic-node3; do
  until [ "$(docker inspect -f '{{.State.Health.Status}}' $c)" = healthy ]; do sleep 2; done
done
# Brand-new nodes carry a few GTIDs from the image's first-start init; the cluster would call them
# "errant". Safe to clear here only because these nodes hold no data yet.
for c in ic-node2 ic-node3; do
  docker exec $c mysql -uroot -proot -e "RESET BINARY LOGS AND GTIDS" 2>/dev/null
done
docker exec -e LC_ALL=C ic-node1 mysqlsh --no-wizard --js --uri root:root@node1:3306 -e "
for (const n of ['node1', 'node2', 'node3']) {
  dba.configureInstance('root:root@' + n + ':3306', {restart: false});
}
const cluster = dba.createCluster('labCluster');
// incremental: replay binlogs to join. 'clone' would need a supervisor to restart mysqld (not in a plain container).
cluster.addInstance('root:root@node2:3306', {recoveryMethod: 'incremental'});
cluster.addInstance('root:root@node3:3306', {recoveryMethod: 'incremental'});
print(JSON.stringify(cluster.status().defaultReplicaSet.topology, null, 1));
" 2>&1 | grep -vE "Using a password|^$"
