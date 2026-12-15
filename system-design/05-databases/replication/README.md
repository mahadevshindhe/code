# Replication

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Replication keeps a copy of the same data on several machines, for three reasons: **availability** (survive a node or zone failure), **read scale** (serve reads from copies) and **latency** (a copy near the user). The hard part is changes: every copy must eventually apply every write, and the design decides what clients can observe in between.

| Topology | Who accepts writes | Examples | Main risk |
|---|---|---|---|
| **Single leader** (primary/replica) | One leader; followers replay its log | PostgreSQL streaming, MySQL binlog, MongoDB replica sets, Kafka partitions | Replication lag; data loss on async failover; split brain |
| **Multi-leader** (active-active) | One leader per region/site | MySQL Group Replication multi-primary, CouchDB, Postgres BDR, Oracle GoldenGate | Write conflicts |
| **Leaderless** | Any replica, with quorums | Cassandra, ScyllaDB, Riak, DynamoDB internals (Dynamo paper) | Stale reads when quorums don't overlap; conflict handling |
| **Consensus-based** | A leader elected by Raft/Paxos; a majority must ack | etcd, CockroachDB, YugabyteDB, Spanner, MongoDB (majority writes), Kafka KRaft | Higher write latency (majority round trip) |

### How writes reach followers

- **Physical log shipping** (PostgreSQL WAL): byte-level page changes. Exact copies, same major version required.
- **Logical / row-based** (MySQL row binlog, PostgreSQL logical replication): row changes. Works across versions; also the feed for CDC (Debezium).
- **Statement-based:** replays SQL. Breaks on non-determinism (`NOW()`, `RAND()`), mostly abandoned.

### When the client gets its ack

| Mode | Ack after | On leader crash | Write availability |
|---|---|---|---|
| **Async** | Leader's local commit | Unreplicated writes are lost | Unaffected by followers |
| **Semi-sync** | Leader + one follower | Nothing lost if that follower is promoted | Blocks if no follower responds (usually falls back to async after a timeout) |
| **Sync (all)** | Every follower | Nothing lost | One slow or dead follower blocks every write |
| **Quorum / majority** | A majority | Nothing lost | Tolerates a minority of failures: the usual production answer |

## 2. Why It Matters for an Architect

- **Async replication means a failover can lose acknowledged writes.** The RPO (recovery point objective) is the replication lag at the moment of the crash. Money and orders usually need semi-sync, majority writes, or a consensus database.
- **Read replicas are eventually consistent.** Reading from them breaks read-your-writes and monotonic reads unless the application routes deliberately ([Consistency Models](../../01-fundamentals/consistency-models)).
- **Failover is the risky operation,** not steady state: detecting failure (timeouts vs false positives), choosing a follower, fencing the old leader so it can't accept writes (split brain), repointing clients.
- **Cross-region replication is a latency budget decision:** synchronous across regions adds 50–150 ms to every write; async across regions means a regional outage loses the tail.
- **Replicas don't protect against bad writes.** A `DELETE` without `WHERE` replicates instantly. Backups and point-in-time recovery are separate requirements.

## 3. Scenario: Replication Lag

[`LeaderFollower`](src/main/java/com/sysdesign/replication/LeaderFollower.java) in `ASYNC` mode: a profile is updated from `Ann` to `Anna`, follower-1 has replicated the change and follower-0 hasn't. The same read returns different answers depending on which replica the load balancer picks. Each follower tracks the last LSN it applied; the gap to the leader is the lag (`pg_stat_replication.replay_lag`, MySQL `Seconds_Behind_Source`).

Lag is usually milliseconds but becomes seconds or minutes under a long-running transaction, a big batch update, network trouble or a follower doing a heavy query.

## 4. Scenario: Read-Your-Writes

A user saves their cart and the next page load (served by a replica) shows the old cart. The fix in the demo: every write returns its **LSN**; the client sends it with its next reads; a replica that hasn't applied that LSN yet is skipped and the read goes to the leader. Alternatives:

- Read from the leader for a short window after a write (sticky by user for N seconds).
- Read from the leader for anything the user can edit (their profile), from replicas for everyone else's data.
- Wait on the replica: PostgreSQL `pg_last_wal_replay_lsn()`, MySQL `WAIT_FOR_EXECUTED_GTID_SET()`, MongoDB causally consistent sessions.

## 5. Scenario: Failover and Lost Writes

The leader crashes after acknowledging 100 writes. Async followers had received 90 and 60.

| Mode | Promoted | Acknowledged writes lost |
|---|---|---|
| `ASYNC` | follower-0 (the most current) | 10 |
| `SEMI_SYNC` | follower-0 (it acked every write) | 0 |
| `SYNC` | either | 0 |

Promoting the most current follower minimizes loss but doesn't remove it. The demo also shows the price of `SYNC`: with one follower down, writes are refused. That's why production systems use "any one of N" (semi-sync) or majority quorums: they survive a follower failure without losing data.

Followers that are *ahead* of the new leader (they received entries the promoted node didn't) must be rewound (`pg_rewind`) or rebuilt, otherwise they diverge.

Split brain: if the old leader was only partitioned, not dead, it may still accept writes. Fencing (STONITH, revoking its storage, epoch/term numbers checked by clients) prevents two leaders.

## 6. Scenario: Leaderless Quorums

[`QuorumStore`](src/main/java/com/sysdesign/replication/QuorumStore.java), N = 3 replicas. A write of `new` reaches replicas {0, 1} only.

- **W = 2, R = 2 (W + R > N):** any 2 replicas read must include one of the 2 written. Reading {1, 2} returns `new`, and **read repair** copies it to replica 2.
- **W = 1, R = 1 (W + R ≤ N):** reading {2} returns `old`. Fast and available, but stale. **Anti-entropy** (Cassandra `nodetool repair`, Merkle trees) converges replicas in the background.

Common settings: Cassandra `QUORUM`/`QUORUM` for strong-ish reads, `LOCAL_QUORUM` per datacenter, `ONE` for latency-critical idempotent data. Even with W + R > N there are edge cases (sloppy quorums with hinted handoff, concurrent writes with clock-based versions, a failed write that partially succeeded), so quorums are not linearizable by themselves.

## 7. Scenario: Multi-Leader Conflicts

[`MultiLeader`](src/main/java/com/sysdesign/replication/MultiLeader.java): `eu` adds a pen to a cart and `us` adds a mug while the regions are disconnected.

- **Last writer wins:** `us` had the later timestamp (its clock was 1 ms ahead), so the pen is silently lost. LWW is the default in Cassandra and many active-active setups. It is safe only when writes are idempotent replacements and losing one is acceptable.
- **Merge (union):** both items survive. This is a CRDT-style resolution (see the OR-Set in [Consistency Models](../../01-fundamentals/consistency-models)). Removals need tombstones or the item comes back.
- **Avoid conflicts:** route all writes for a given key (user, tenant) to one "home" region. Most production active-active systems do this.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Ack mode | Async: lowest latency, RPO > 0 | Sync/quorum: RPO = 0, higher latency, availability depends on replicas |
| Reads | From leader: always fresh, leader is the bottleneck | From replicas: scale, stale reads to manage |
| Topology | Single leader: simple, no conflicts | Multi-leader/leaderless: local writes everywhere, conflict resolution |
| Failover | Automatic: fast, risk of false positives and split brain | Manual: slower, a human checks before promoting |
| Cross-region | Sync: no regional data loss, +RTT per write | Async: fast, loses the replication tail in a disaster |

## 9. Anti-patterns

- **Reading your own write from a replica** without a token or leader routing.
- **Assuming failover loses nothing** with async replication.
- **Automatic failover without fencing** the old leader.
- **Long analytics queries on a hot standby** (they cause lag or conflicts; PostgreSQL `hot_standby_feedback` then bloats the leader). Use a dedicated replica or CDC to a warehouse.
- **Treating replicas as backups.**
- **LWW on data where every write matters** (counters, carts, balances).
- **Counting on clocks** to order writes across machines.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Route reads to replicas | Spring `AbstractRoutingDataSource` keyed on `TransactionSynchronizationManager.isCurrentTransactionReadOnly()`, wrapped in `LazyConnectionDataSourceProxy`; `@Transactional(readOnly = true)` |
| Driver-level routing | PostgreSQL JDBC `targetServerType=primary|preferSecondary`, MySQL Connector/J `replication:` URLs, AWS Advanced JDBC Wrapper (fast failover) |
| Managed HA | Amazon RDS/Aurora Multi-AZ, Cloud SQL HA, Patroni (PostgreSQL on Kubernetes), MySQL InnoDB Cluster |
| MongoDB | `ReadPreference`, `WriteConcern.MAJORITY`, `ReadConcern.MAJORITY`, causally consistent `ClientSession` |
| Cassandra | DataStax driver `ConsistencyLevel.LOCAL_QUORUM` per statement |
| Monitoring | `pg_stat_replication`, MySQL `SHOW REPLICA STATUS`, Micrometer gauges for lag; alert on lag, not only on "replica up" |

## 11. Design Checklist

- [ ] RPO and RTO stated per data set; ack mode chosen to match
- [ ] Read routing defined: which reads may be stale, and for how long
- [ ] Read-your-writes handled for user-edited data
- [ ] Failover tested regularly; fencing in place; client reconnect behavior known
- [ ] Replication lag monitored and alerted
- [ ] Backups and point-in-time recovery exist independently of replicas
- [ ] For multi-leader or leaderless: conflict resolution chosen per data type

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`LeaderFollower`](src/main/java/com/sysdesign/replication/LeaderFollower.java) | Log + LSNs; async / semi-sync / sync; lag; read-your-writes token; failover loss |
| [`QuorumStore`](src/main/java/com/sysdesign/replication/QuorumStore.java) | N/W/R quorums, read repair, anti-entropy |
| [`MultiLeader`](src/main/java/com/sysdesign/replication/MultiLeader.java) | Concurrent writes in two regions; LWW vs merge |
| [`ReplicationDemo`](src/main/java/com/sysdesign/replication/ReplicationDemo.java) | Runs all five scenarios |

### Run it

From `05-databases/`:

```bash
mvn test -pl replication
java -cp replication/target/classes com.sysdesign.replication.ReplicationDemo
```

---

## 13. Interview Questions

1. **Sync vs async replication?**
   Sync waits for followers before acking: no loss on failover, higher latency, lower availability. Async acks immediately: fast, but a crash loses the unreplicated tail. Semi-sync or majority quorums are the usual compromise.

2. **What is replication lag and what problems does it cause?**
   The delay between a write on the leader and its application on a follower. It breaks read-your-writes, monotonic reads (two replicas at different lag), and makes failover lose data.

3. **How do you implement read-your-writes with replicas?**
   Track the LSN/GTID of the user's last write and read only from replicas that have applied it, or route to the leader for a window after writes, or for the user's own data.

4. **What is split brain and how do you prevent it?**
   Two nodes both believe they're leader and accept writes. Prevent with consensus-based election (majority), fencing tokens/epochs, and STONITH.

5. **Explain W + R > N.**
   With N replicas, a write acknowledged by W and a read from R must share at least one replica, so the read sees the latest acknowledged value (barring sloppy quorums and concurrent-write edge cases).

6. **How are conflicts resolved in multi-leader replication?**
   Avoid them by routing a key to a home region; otherwise LWW (lossy), merge functions/CRDTs, or keep siblings with version vectors and let the application resolve.

7. **Physical vs logical replication?**
   Physical ships WAL pages: exact, fast, same version only. Logical ships row changes: cross-version, selective tables, and feeds CDC; doesn't replicate DDL automatically (PostgreSQL).

8. **Are replicas a backup?**
   No: corruption, bad deploys and deletes replicate too. You need snapshots plus WAL archiving for point-in-time recovery.

9. **How does Raft-based replication differ from leader-follower with semi-sync?**
   Raft elects the leader by majority and commits an entry once a majority has it, so failover is automatic and safe (no split brain, no lost commits). Classic leader-follower relies on external tooling for election and fencing.

---

## 14. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 5 (Replication)
- DeCandia et al., *Dynamo: Amazon's Highly Available Key-value Store* (SOSP 2007)
- Ongaro, Ousterhout, *In Search of an Understandable Consensus Algorithm (Raft)* (2014)
- PostgreSQL docs, *High Availability, Load Balancing, and Replication*
- MySQL docs, *Semisynchronous Replication* and *Group Replication*
- Apache Cassandra docs, *Tunable Consistency* and *Read Repair*
