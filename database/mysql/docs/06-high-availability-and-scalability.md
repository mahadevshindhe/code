# Level 6 – High Availability and Scalability

Topics 63–77. Goal: design MySQL topologies that survive failures and grow with load, and know what each choice costs in consistency.

---

## 63. MySQL replication architecture

```
 SOURCE                                        REPLICA
 ┌──────────────────────────┐                 ┌──────────────────────────────────────┐
 │ client txn → InnoDB      │                 │ Receiver (I/O) thread                │
 │      ↓ commit (2PC)      │   binlog events │   ↓ writes                           │
 │ binary log  ─────────────┼── dump thread ─►│ relay log                            │
 │                          │                 │   ↓ Coordinator thread               │
 │                          │                 │ Applier (SQL) workers ×N (parallel)  │
 │                          │                 │   ↓ apply to InnoDB (+ own binlog)   │
 └──────────────────────────┘                 └──────────────────────────────────────┘
```

- The **replica pulls**: its receiver thread connects to the source, and the source's binlog dump thread streams events.
- **Parallel apply**: `replica_parallel_workers` (default 4 in 8.4) plus `replica_preserve_commit_order=ON`. Transactions are scheduled using **WRITESET** dependency tracking, so non-conflicting transactions apply in parallel. This is the main tool against lag.
- **Replication is logical** (row events), so the replica can have different indexes or even a different engine, and can serve as a delayed replica.

Topologies: source → replicas (fan-out); chained (source → intermediate → replicas); **multi-source** (one replica, many sources, for consolidation); circular or active-active (avoid it without conflict handling; use Group Replication instead).

8.4 terminology: `CHANGE REPLICATION SOURCE TO`, `START REPLICA`, `SHOW REPLICA STATUS`. The old MASTER/SLAVE syntax was removed.

---

## 64. Source-replica replication

Setup (GTID-based; see topic 67):

```ini
# source my.cnf
server_id = 1
log_bin = binlog
binlog_format = ROW
gtid_mode = ON
enforce_gtid_consistency = ON

# replica my.cnf
server_id = 2
read_only = ON
super_read_only = ON
relay_log = relay-bin
gtid_mode = ON
enforce_gtid_consistency = ON
```

```sql
-- on source
CREATE USER 'repl'@'10.0.%' IDENTIFIED BY '***' REQUIRE SSL;
GRANT REPLICATION SLAVE ON *.* TO 'repl'@'10.0.%';

-- seed the replica: CLONE plugin (8.0.17+), or MySQL Shell dumpInstance/loadDump, or xtrabackup
-- on replica
CHANGE REPLICATION SOURCE TO
  SOURCE_HOST = 'source.db', SOURCE_USER = 'repl', SOURCE_PASSWORD = '***',
  SOURCE_AUTO_POSITION = 1, SOURCE_SSL = 1;
START REPLICA;
SHOW REPLICA STATUS\G
-- check: Replica_IO_Running=Yes, Replica_SQL_Running=Yes, Seconds_Behind_Source, Last_Error
```

**Monitoring lag.** `Seconds_Behind_Source` is approximate and can read 0 while the receiver is disconnected. Better: a heartbeat table (pt-heartbeat), or comparing `gtid_executed` on source and replica, or `performance_schema.replication_applier_status_by_worker`.

**Causes of lag:** large transactions (a single 10M-row `DELETE`), DDL, tables without a PK (each row event becomes a full scan on the replica!), single-threaded apply, weaker replica hardware.

---

## 65. Asynchronous replication

The default. The source commits and returns to the client **without waiting** for any replica.

```
Client ─commit─► Source: InnoDB commit + binlog ─► ACK to client
                         └── later ──► replica receives & applies
```

| Pros | Cons |
|---|---|
| Lowest write latency | **Data loss on failover**: transactions committed on the source but not yet received by a replica are lost |
| Replicas can be far away or slow | Replicas are eventually consistent (stale reads) |

RPO > 0. Acceptable for many systems, or for DR replicas in another region.

---

## 66. Semisynchronous replication

The source waits until **at least N replicas have received and written the transaction to their relay log** (an ACK) before acknowledging the commit to the client.

```ini
# source
plugin_load_add = 'semisync_source.so'
rpl_semi_sync_source_enabled = ON
rpl_semi_sync_source_wait_for_replica_count = 1
rpl_semi_sync_source_wait_point = AFTER_SYNC     # lossless (default)
rpl_semi_sync_source_timeout = 1000              # ms, then FALLS BACK TO ASYNC
# replica
plugin_load_add = 'semisync_replica.so'
rpl_semi_sync_replica_enabled = ON
```

- **AFTER_SYNC** (lossless): the source waits for the ACK *before* committing in the engine, so no other client can see data that might be lost.
- The **timeout fallback** means that during a network blip you are silently back to async. Alert on `Rpl_semi_sync_source_status = OFF`.
- Cost: about one network round trip of added commit latency. Keep the ACKing replica in the same region or AZ group.
- "Received", not "applied": the replica may still be behind for reads.

---

## 67. GTID replication

**GTID = `source_uuid:transaction_number`**, for example `3E11FA47-71CA-11E1-9E33-C80AA9429562:23`. Every transaction has a globally unique ID.

- `gtid_executed`: the set of all GTIDs applied on this server.
- With `SOURCE_AUTO_POSITION=1`, the replica tells the source which GTIDs it has, and the source sends the rest. There are **no binlog file/position coordinates**, which makes failover and re-pointing replicas trivial.
- Required for Group Replication and InnoDB Cluster.

```sql
SELECT @@gtid_executed;
SELECT GTID_SUBSET(@@global.gtid_executed, 'other-server-set');  -- compare servers
-- skip a broken transaction (careful!)
SET GTID_NEXT = 'uuid:1234'; BEGIN; COMMIT; SET GTID_NEXT = 'AUTOMATIC';
```

`enforce_gtid_consistency` rejects non-transactional statements that cannot be logged safely, such as `CREATE TABLE ... SELECT` before 8.0.21, or mixing InnoDB and MyISAM in one transaction.

**Errant transactions:** a write made directly on a replica creates a GTID that the source does not have. It breaks failover. Prevent it with `super_read_only=ON` on replicas.

---

## 68. Read replicas and read-write splitting

**Pattern:** writes go to the source; reads that tolerate staleness go to replicas.

Implementation options:

| Where | How | Notes |
|---|---|---|
| App (Spring) | `AbstractRoutingDataSource` keyed on `@Transactional(readOnly=true)` | Full control; app knows replica topology |
| Driver | Connector/J `jdbc:mysql:replication://src,replica1,replica2/shop` + `conn.setReadOnly(true)` | Simple |
| Proxy | **MySQL Router** (R/W and R/O ports, or the 8.2+ read/write splitting port), **ProxySQL** query rules | Transparent to app; adds a hop |

Spring routing sketch:
```java
public class RoutingDataSource extends AbstractRoutingDataSource {
    @Override protected Object determineCurrentLookupKey() {
        return TransactionSynchronizationManager.isCurrentTransactionReadOnly() ? "replica" : "primary";
    }
}
// Wrap in LazyConnectionDataSourceProxy so the key is decided after the transaction starts.
```

**Consistency problems and fixes:**
- **Read-your-writes**: a user saves, then reads from a lagging replica and sees old data. Fixes: route that user's reads to the primary for N seconds after a write; or use **GTID-based waiting** (`SELECT WAIT_FOR_EXECUTED_GTID_SET('gtid', 1)` on the replica, passing the GTID from the write, available through session tracking); or Group Replication `group_replication_consistency=BEFORE`.
- Monotonic reads: pin a session to one replica.
- Never send reads that feed a write decision ("check balance, then debit") to a replica.

---

## 69. MySQL Group Replication

**Concept.** A group of 3–9 MySQL servers that replicate using a **Paxos-based group communication system (XCom)**. Each transaction is **certified** by a majority before commit: a virtually synchronous, conflict-detecting replication.

```
        ┌──────────── consensus (majority) ────────────┐
  Primary (R/W) ◄──────────► Secondary (R/O) ◄──────────► Secondary (R/O)
```

- **Single-primary mode** (recommended): one writer, automatic primary election on failure.
- **Multi-primary mode**: all members accept writes. Conflicting concurrent writes to the same rows mean that **first certified wins and the other gets a rollback error**. Use it with care.
- Requirements: InnoDB, a **PK on every table**, GTID, `binlog_format=ROW`, low-latency network (same region).
- **Quorum**: 3 nodes tolerate 1 failure; 5 tolerate 2. A minority partition blocks writes, so there is no split brain.
- **Flow control** throttles writers when a member falls behind on applying.
- `group_replication_consistency`: `EVENTUAL` (default), `BEFORE_ON_PRIMARY_FAILOVER`, `BEFORE`, `AFTER`, `BEFORE_AND_AFTER`. This trades latency for read-your-writes guarantees across members.

```sql
SELECT member_host, member_state, member_role FROM performance_schema.replication_group_members;
```

**Limits:** large transactions (above `group_replication_transaction_size_limit`) fail; write throughput is bounded by the slowest majority member plus network round trips; it is not designed for WAN (use ClusterSet for that).

---

## 70. InnoDB Cluster

**Concept.** Oracle's integrated HA solution:

```
            Java apps (Connector/J / HikariCP)
                       │
                MySQL Router(s)           ← routes R/W to primary, R/O to secondaries
                       │
     ┌─────────────────┼─────────────────┐
  Primary          Secondary         Secondary     ← Group Replication
                       ▲
                 MySQL Shell (AdminAPI: dba.*) ← deploy / manage / monitor
```

= **Group Replication + MySQL Router + MySQL Shell AdminAPI**.

```js
// MySQL Shell (mysqlsh --js)
dba.configureInstance('admin@db1:3306')
var cluster = dba.createCluster('shopCluster')
cluster.addInstance('admin@db2:3306', {recoveryMethod: 'clone'})
cluster.addInstance('admin@db3:3306', {recoveryMethod: 'clone'})
cluster.status()
cluster.setPrimaryInstance('db2:3306')     // planned switchover
```

Related offerings:
- **InnoDB ClusterSet**: a primary cluster plus replica clusters in other regions (async), with controlled switchover and failover for DR.
- **InnoDB ReplicaSet**: async replication managed by the AdminAPI, with manual failover. Simpler, for 2 nodes.

---

## 71. MySQL Router

**Concept.** A lightweight, stateless TCP proxy that knows the cluster topology (from metadata and GR state) and routes connections.

Default ports (classic protocol): **6446 = read/write** (to the primary), **6447 = read-only** (round-robin across secondaries), and 6450 = **read/write splitting** (8.2+, the router routes per statement and per transaction). X Protocol uses 6448/6449.

```bash
mysqlrouter --bootstrap admin@db1:3306 --directory /opt/router --user=mysqlrouter
/opt/router/start.sh
```

```properties
# Spring Boot: point writers and readers at different ports
spring.datasource.url=jdbc:mysql://router:6446/shop
app.datasource.readonly.url=jdbc:mysql://router:6447/shop
```

**Deployment:** run Router **next to the application** (as a sidecar in Kubernetes, or on the app host) to avoid making it a single point of failure, or put several instances behind a load balancer.

**On failover**, Router sends new connections to the new primary, and existing connections to the old primary are dropped. **Your Java app must retry**: HikariCP evicts the broken connections, and the transaction must be retried at the service layer (idempotently).

Alternative: **ProxySQL**, which offers query routing rules, connection multiplexing, query caching, and firewall features.

---

## 72. Failover and disaster recovery

**Failover types:**

| | Trigger | Data loss | Downtime |
|---|---|---|---|
| **Planned switchover** | Maintenance or upgrade | None | Seconds |
| **Automatic failover** (GR / InnoDB Cluster) | Primary failure detected by the group | None for committed transactions (consensus) | ~5–30 s (detection + election + app reconnect) |
| **Manual / orchestrated** (async replication, Orchestrator, MHA) | Primary failure | Possible (async) | Minutes |
| **DR failover** (ClusterSet or region replica) | Region outage | Async lag | Minutes, often a human decision |

**Failover checklist (async topologies):**
1. Fence the old primary (prevent split brain: STONITH, revoke the VIP, `super_read_only`).
2. Choose the most advanced replica (highest `gtid_executed`).
3. Promote it: `STOP REPLICA; RESET REPLICA ALL; SET GLOBAL super_read_only=OFF, read_only=OFF;`
4. Re-point the other replicas (`SOURCE_AUTO_POSITION=1`).
5. Switch traffic (DNS, VIP, Router, ProxySQL, service discovery).
6. Later, rebuild the old primary as a replica (with CLONE).

**App-side requirements:** short connect and socket timeouts, retries with backoff, idempotent writes (idempotency keys), and no assumption that the primary is fixed. **Test failover regularly** (game days, chaos engineering).

---

## 73. Backup and restore strategies

| Type | Tool | Speed | Granularity | Notes |
|---|---|---|---|---|
| **Logical** | `mysqldump`, **MySQL Shell `util.dumpInstance/dumpSchemas`** (parallel, compressed), mydumper | Slow restore for large DBs | Object or row level, portable across versions | Shell dump/load is much faster than mysqldump |
| **Physical (hot)** | **Percona XtraBackup**, MySQL Enterprise Backup | Fast | Whole instance | Copies InnoDB files + redo; supports incremental |
| **Snapshot** | LVM, EBS, cloud disk snapshots | Very fast | Whole volume | Needs consistency (FTWRL, or crash-consistent with InnoDB recovery) |
| **CLONE plugin** | `CLONE INSTANCE FROM` | Fast | Whole instance | Provisioning replicas, not long-term backups |
| **Binlog archive** | `mysqlbinlog --read-from-remote-server --raw --stop-never` | Continuous | Transaction | Enables PITR (topic 74) |

```bash
# consistent logical dump of one schema (InnoDB, no locking)
mysqldump --single-transaction --routines --triggers --events --source-data=2 \
  --set-gtid-purged=ON shop | gzip > shop_$(date +%F).sql.gz

# MySQL Shell parallel dump / load
mysqlsh admin@db -- util dump-instance /backups/2026-12-14 --threads=8
mysqlsh admin@restore -- util load-dump /backups/2026-12-14 --threads=8

# XtraBackup full + incremental
xtrabackup --backup --target-dir=/bk/full
xtrabackup --backup --target-dir=/bk/inc1 --incremental-basedir=/bk/full
xtrabackup --prepare --target-dir=/bk/full
```

**Golden rules:**
- **3-2-1**: 3 copies, 2 media types, 1 offsite or in another account (ideally immutable, to survive ransomware).
- Take backups from a **replica** so the primary is not loaded.
- **A backup that has never been restored is not a backup.** Automate restore tests and measure the restore time (that is your RTO).
- Encrypt backups and restrict who can read them.

---

## 74. Point-in-time recovery

**Concept.** Restore the last full backup, then replay the binlogs up to just **before** the bad event (an accidental `DELETE`, or a bad deploy).

```
 full backup (Sun 02:00) ──► binlogs ──────────────────────► ✗ DROP TABLE (Tue 14:32:10)
 restore ─────────────────► replay up to Tue 14:32:09 ─┘
```

```bash
# 1. restore full backup to a NEW instance (never overwrite prod blindly)
# 2. find the bad event
mysqlbinlog --base64-output=DECODE-ROWS -vv binlog.000231 | grep -n -B5 "DROP TABLE"
# 3. replay up to it (GTID-based is most precise)
mysqlbinlog --skip-gtids=false --exclude-gtids='3E11FA47-...:5021' \
  binlog.000229 binlog.000230 binlog.000231 | mysql -uroot -p
# or by time / position
mysqlbinlog --stop-datetime="2026-12-14 14:32:09" binlog.000229 ... | mysql
```

Faster alternative: point a temporary instance at the archived binlogs **as a replica** and use `START REPLICA SQL_THREAD UNTIL SQL_BEFORE_GTIDS='uuid:5021'`. This gives parallel apply.

**Requirements:** binlogs retained (and archived offsite) at least as far back as the oldest backup you would restore from; `binlog_format=ROW`; GTIDs on.

**Architect's view.** For "one table was damaged", restore to a side instance and copy back only the affected rows or table. That avoids rolling back the whole database and losing everyone else's good writes.

---

## 75. Horizontal and vertical scaling

| | Vertical (scale up) | Horizontal (scale out) |
|---|---|---|
| How | Bigger CPU, RAM, NVMe, IOPS | More nodes: replicas for reads, shards for writes |
| Complexity | None for the app | Reads: routing and staleness. Writes: sharding (high complexity) |
| Limit | The largest machine, cost curve | Practically none, with a design cost |
| Failure | Single big node (needs HA anyway) | Partial failures to handle |

**The scaling ladder** (exhaust each step before moving to the next):
1. Query and index optimization, removing N+1s (often 10–100×).
2. Application caching (Redis, Caffeine).
3. Vertical scaling (a modern single box handles tens of thousands of TPS and multiple TB).
4. **Read replicas** for read-heavy workloads.
5. Archive or partition cold data; move analytics to an OLAP store (CDC → warehouse).
6. **Functional partitioning**: split by bounded context or service (each its own DB).
7. **Sharding** for write throughput or data size beyond one node (topic 77).
8. Distributed SQL engines (Vitess, TiDB, PlanetScale) when sharding operations outgrow in-house tooling.

---

## 76. Database partitioning

**Concept.** Split **one table** into partitions **inside one MySQL instance**. The application still sees one table. The optimizer skips irrelevant partitions (**partition pruning**).

| Type | Use |
|---|---|
| **RANGE / RANGE COLUMNS** | Time series: monthly partitions |
| **LIST / LIST COLUMNS** | Discrete values: region, tenant tier |
| **HASH / KEY** | Even spread (less useful; no pruning on ranges) |
| Subpartitioning | RANGE + HASH |

```sql
CREATE TABLE event_log (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  created_at DATETIME NOT NULL,
  payload    JSON,
  PRIMARY KEY (id, created_at)          -- partition key MUST be part of every unique key
) PARTITION BY RANGE COLUMNS (created_at) (
  PARTITION p2026_11 VALUES LESS THAN ('2026-12-01'),
  PARTITION p2026_12 VALUES LESS THAN ('2027-01-01'),
  PARTITION pmax     VALUES LESS THAN (MAXVALUE)
);

EXPLAIN SELECT * FROM event_log WHERE created_at >= '2026-12-10';   -- partitions: p2026_12,pmax

-- Retention: drop a month instantly (vs a DELETE of millions of rows)
ALTER TABLE event_log DROP PARTITION p2026_11;
ALTER TABLE event_log REORGANIZE PARTITION pmax INTO (
  PARTITION p2027_01 VALUES LESS THAN ('2027-02-01'),
  PARTITION pmax VALUES LESS THAN (MAXVALUE));
-- Archive: EXCHANGE PARTITION p2026_11 WITH TABLE event_log_2026_11;
```

**When it helps:** time-based retention and archiving, and queries that always filter on the partition key.
**When it doesn't:** it is **not** a scaling solution for write throughput (same server). Queries without the partition key hit every partition. **No foreign keys** are allowed on partitioned tables. Every unique key must include the partition column.

---

## 77. Sharding strategies

**Concept.** Split data **across multiple MySQL instances** (shards). Each holds a subset of rows. This is the only way to scale writes horizontally.

| Strategy | How | Pros | Cons |
|---|---|---|---|
| **Hash-based** | `shard = hash(customer_id) % N` | Even distribution | Resharding moves data (use consistent hashing or many virtual shards) |
| **Range-based** | id 1–1M → shard 1 … | Range scans, simple | Hotspots on the newest range |
| **Directory / lookup** | A mapping table `tenant → shard` | Flexible; move tenants individually | The lookup service is critical (cache it) |
| **Geo / tenant-based** | EU tenants → EU shard | Data residency, isolation | Uneven shard sizes |

**Choosing the shard key** (the most important decision):
- High cardinality, even distribution, present in **almost every query**.
- Co-locate data that is joined or transacted together (customer + orders + items share `customer_id`). This is the **aggregate root** again.
- Avoid keys that create hot shards (a celebrity tenant, or today's date).

**What you lose:** cross-shard joins, cross-shard transactions (use sagas), global unique constraints, global auto-increment (use Snowflake ids or UUIDv7), and simple reporting (feed a warehouse through CDC).

**Implementation options:**
- **App-level**: a sharding-aware repository or routing DataSource. Most control, most code.
- **Apache ShardingSphere-JDBC**: a JDBC-level sharding library for Java (rules in YAML).
- **Vitess**: a proxy layer (VTGate) plus resharding workflows. It powers YouTube, Slack and PlanetScale.
- **Distributed SQL** (TiDB, a MySQL-compatible alternative).

**Resharding** is the operational pain point: plan for 4–10× logical shards (virtual buckets) mapped to physical servers from day one.
