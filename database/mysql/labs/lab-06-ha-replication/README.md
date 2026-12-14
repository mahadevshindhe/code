# Lab 06 – High Availability and Scalability (topics 63–77)

Docs: [06-high-availability-and-scalability.md](../../docs/06-high-availability-and-scalability.md)

This lab runs its **own** containers (stop the main lab first if memory is tight: `cd .. && docker compose stop`).
Scripts are bash: use Git Bash, WSL, macOS or Linux.

| Part | Containers | Ports |
|---|---|---|
| A. Replication, PITR, failover, partitioning, sharding | `mysql-source`, `mysql-replica`, `mysql-recovery` (profile `pitr`) | 3308, 3309, 3310 |
| B. InnoDB Cluster + Router (`cluster/`) | `ic-node1..3`, `ic-router` | 3321–3323, 6446/6447/6450 |

## Part A – source/replica

```bash
docker compose up -d
./setup-replication.sh          # GTID auto-position replication, replica set super_read_only
./solutions.sh                  # reference walkthrough of every exercise below (~1 minute)
docker compose --profile pitr down -v   # reset
```

Do each exercise by hand first, in `docker exec -it mysql-source mysql -uroot -proot` and `docker exec -it mysql-replica mysql -uroot -proot`.

**6.1 Replication internals (topics 63, 64, 67).** Read `SHOW REPLICA STATUS\G`, then the Performance Schema tables `replication_connection_status` and `replication_applier_status_by_worker`. How many applier workers are there? Compare `@@gtid_executed` on both servers.

**6.2 Data flow and protection (topics 64, 68).** Create `ha.orders` on the source and confirm the rows appear on the replica. Measure lag with a heartbeat table. Try to write on the replica as root: why is it refused, and what problem does that prevent?

**6.3 Async vs semisync (topics 65, 66).** Enable semisync on both sides and confirm `Rpl_semi_sync_source_status = ON`. Stop the replica's IO thread and commit on the source: how long does the commit take, and what is the semisync status afterwards? Why is that silent fallback dangerous, and what should you alert on?

**6.4 Read-your-writes (topic 68).** After a write on the source, read its GTID set and make the replica wait for it with `WAIT_FOR_EXECUTED_GTID_SET` before reading. (In Java, Connector/J can return the GTID per commit: `session_track_gtids`.)

**6.5 Backup and point-in-time recovery (topics 73, 74).**
1. Take a consistent logical backup with `mysqldump --single-transaction --set-gtid-purged=ON`.
2. Write more rows, then "accidentally" `DROP TABLE ha.orders`, and keep writing.
3. Find the GTID of the `DROP` with `SHOW BINLOG EVENTS`.
4. Start the recovery server (`docker compose --profile pitr up -d recovery`) and restore the backup into it.
5. Make it a replica of the source with `START REPLICA UNTIL SQL_BEFORE_GTIDS = '<drop gtid>'`.
6. Copy the recovered rows back to production as a side table.

Why is this better than restoring over production?

**6.6 Failover (topic 72).** Stop the source (`docker stop mysql-source`). Promote the replica: stop replication, `RESET REPLICA ALL`, then make it writable. Start the old source and attach it as a replica of the new primary using GTID auto-position. What would have been lost with async replication if the replica had been behind?

**6.7 Partitioning (topics 75, 76).** Create a `RANGE COLUMNS` monthly-partitioned `event_log`, check partition pruning with `EXPLAIN`, drop the oldest month, and split `pmax`. Try adding a foreign key to it.

**6.8 Sharding (topic 77).** Two schemas stand in for two shard servers. Build a directory of 16 virtual buckets mapped to 2 shards, and route `customer_id` with `CRC32(id) % 16`. Then explain how you would move bucket 7 to a third shard without downtime, and what happens to a query that does not filter on `customer_id`.

## Part B – InnoDB Cluster (`cluster/`)

```bash
cd cluster
docker compose up -d
./setup-cluster.sh                          # MySQL Shell AdminAPI: configureInstance, createCluster, addInstance
docker compose --profile router up -d router
./solutions.sh                              # walkthrough below (~1 minute)
docker compose --profile router down -v     # reset
```

**6.9 Group Replication (topic 69).** List the members and their roles from `performance_schema.replication_group_members`.

**6.10 InnoDB Cluster + Router (topics 70, 71).** Connect through Router on 6446, 6447 and 6450 (from inside a node: `docker exec -it ic-node3 mysql -h router -P 6447 -uroot -proot`) and run `SELECT @@hostname` several times on each port. Which port sends a plain `SELECT` to a secondary but a read/write transaction to the primary?

**6.11 Automatic failover (topic 72).** Stop the primary container. How long until 6446 reaches a new primary? Check `dba.getCluster().status()` in `mysqlsh`. Start the old primary again: does it rejoin by itself? Finish with a planned switchover (`cluster.setPrimaryInstance`).

**Questions.**
- A 3-node group survives one failure. What happens to writes if two nodes are lost?
- Why does Group Replication require a primary key on every table?
- Your Java app is connected through 6446 during the failover. What does HikariCP see, and what must the service layer do? (docs, topics 71 and 99)
