# CAP and PACELC

> Status: DONE · Module 01 – Fundamentals · Code: [`src/main/java/com/sysdesign/cap`](src/main/java/com/sysdesign/cap)

## 1. Concept

### The CAP theorem

In a distributed data store, when a **network partition** happens, you must choose between:

| Letter | Property | Precise meaning |
|---|---|---|
| **C** | Consistency | Every read returns the most recent write or an error (this is **linearizability**, not the "C" in ACID) |
| **A** | Availability | Every request to a non-failed node gets a non-error response (possibly stale) |
| **P** | Partition tolerance | The system keeps working when messages between nodes are lost or delayed |

Formulated by Eric Brewer (2000), proven by Gilbert & Lynch (2002).

**The common misreading is "pick any 2 of 3".** Networks *do* partition (switch failures, misconfigured firewalls, GC pauses that look like dead nodes, cloud AZ outages), so for any distributed system **P is not optional**. The real statement is:

> **When a partition happens, choose C or A.** When there is no partition, you can have both.

```
                 Network partition
     ┌───────────────┐   ✂   ┌───────────────────────┐
     │  n1      n2   │       │   n3     n4     n5    │
     └───────────────┘       └───────────────────────┘
       minority (2/5)            majority (3/5)

  CP: n1/n2 return errors        CP: n3–n5 keep serving
  AP: n1/n2 keep serving         AP: n3–n5 keep serving
      (sides diverge)                (sides diverge)
```

- **CP** systems refuse requests they can't serve consistently (the minority side returns errors or times out).
- **AP** systems answer every request, accepting that the two sides diverge and must be reconciled later.
- **CA** only exists on a single node (or a system that assumes the network never fails). A single PostgreSQL server is "CA", which really means "not distributed".

### PACELC: the more useful version

Daniel Abadi (2010) pointed out that CAP only describes the rare partition case. Most of the time there is no partition, and the trade-off is **latency vs consistency**:

```
if (Partition)  choose Availability or Consistency
else            choose Latency     or Consistency
```

Waiting for replicas to confirm a write (consistency) takes time (latency) on **every request**, not just during failures. For most architecture decisions, the **ELC** part matters more than the PAC part.

| System | If partition (PA/PC) | Else (EL/EC) | Notes |
|---|---|---|---|
| DynamoDB, Cassandra (default) | **PA** | **EL** | Tunable per request; strong reads/quorum move it toward PC/EC |
| MongoDB (majority read/write concern) | **PC** | **EC** | Primary-based; minority side can't elect a primary |
| HBase, ZooKeeper, etcd, Consul | **PC** | **EC** | Consensus (Raft/ZAB) needs a majority |
| Google Spanner, CockroachDB, YugabyteDB | **PC** | **EC** | Pays latency for global strong consistency |
| Couchbase, Riak | **PA** | **EL** | |
| PostgreSQL / MySQL + async replicas | **PA** for replica reads | **EL** | Replicas serve stale reads; writes need the primary |
| PostgreSQL + synchronous replication | **PC** | **EC** | Commit waits for the sync standby |

Classifications describe default/typical settings. Many systems let you choose per request, which is the most useful fact to know about them.

---

## 2. Why It Matters for an Architect

- Every replicated database, cache, queue and service registry makes this choice for you. **You need to know which choice it made**, and whether it matches the business requirement.
- The decision is **per use case, not per system**. In one e-commerce platform:

| Use case | Choice | Why |
|---|---|---|
| Account balance, payments, inventory decrement | **CP** | Overselling or double-spending is worse than a brief error |
| Shopping cart | **AP** | Never refuse "add to cart"; merge carts later |
| Product catalog, reviews | **AP / EL** | Slightly stale is fine; must be fast |
| Unique username / coupon redemption | **CP** | Uniqueness needs a single source of truth |
| Social likes / view counters | **AP / EL** | Approximate is fine |
| Distributed locks, leader election, config | **CP** | Two leaders (split brain) corrupts data |

---

## 3. CP in Detail

A CP system requires a **majority (quorum)** of nodes to agree before it accepts a read or write. Two majorities always overlap, so two sides can never both accept conflicting writes.

During a partition:
- The **majority side** keeps working.
- The **minority side** rejects requests (errors, timeouts, or "no leader").
- With an even split (e.g. 2 | 2) **neither** side has a majority and the whole system is unavailable. That's why clusters use an **odd** number of nodes (3, 5, 7).

| Cluster size | Majority | Node failures tolerated |
|---|---|---|
| 3 | 2 | 1 |
| 4 | 3 | 1 (no better than 3) |
| 5 | 3 | 2 |
| 7 | 4 | 3 |

> **Code:** [`cluster/ReplicatedKvStore`](src/main/java/com/sysdesign/cap/cluster/ReplicatedKvStore.java) in `Mode.CP`:
> ```
> Minority side write -> ERROR: n1 reaches 2 of 5 nodes; majority is 3
> Majority side write -> OK, read on n4 = 8
> After heal, read on n1 = 8 (never saw a conflicting value)
> ```

---

## 4. AP in Detail

An AP system keeps accepting reads and writes on both sides of the partition. The cost:

1. **Stale reads**: each side sees only its own writes.
2. **Conflicts**: both sides may update the same key.
3. **Reconciliation** after healing. The strategy decides whether data is lost:

| Strategy | How | Risk |
|---|---|---|
| **Last-write-wins (LWW)** | Keep the version with the highest timestamp | **Silently drops** the other write; clock skew can make an older write "win" |
| **Version vectors + siblings** | Detect concurrent writes and keep both; the client merges | App must implement the merge |
| **CRDTs** | Data types that merge automatically (counters, sets, maps) | Limited to what CRDTs can model |
| **Application merge** | Domain-specific (union of cart items) | Custom code per type |

> **Code:** `ReplicatedKvStore` in `Mode.AP`:
> ```
> Both sides accept writes. n1 sees [book, pen], n4 sees [book, lamp]
> After heal + anti-entropy (last-write-wins): [book, lamp] -> the pen was silently lost
> ```
> Amazon's Dynamo paper describes exactly this cart problem; they kept both versions and merged them. See [consistency-models](../consistency-models) for version vectors and CRDTs.

---

## 5. Tunable Consistency: Quorums (N, W, R)

Dynamo-style stores (Cassandra, DynamoDB, Riak, ScyllaDB) let you pick per request:

- **N**: replicas per key
- **W**: replicas that must acknowledge a write
- **R**: replicas asked on a read

**If W + R > N, read and write sets overlap**, so a read sees the latest acknowledged write.

| Config | Latest read? | Writes survive | Reads survive | Typical use |
|---|---|---|---|---|
| N=3, W=1, R=1 | ✗ | 2 nodes down | 2 nodes down | Max speed, logs, metrics |
| N=3, W=2, R=2 (QUORUM) | ✓ | 1 down | 1 down | **Default balanced choice** |
| N=3, W=3, R=1 | ✓ | 0 down | 2 down | Read-heavy, rare writes |
| N=5, W=3, R=3 | ✓ | 2 down | 2 down | Higher durability |

Caveats: W + R > N doesn't give full linearizability by itself (concurrent writes, sloppy quorums and hinted handoff, failed partial writes). Cassandra adds **lightweight transactions** (Paxos) for compare-and-set.

Cassandra mapping: `ONE`, `QUORUM`, `LOCAL_QUORUM` (quorum within one datacenter: low latency and consistent in that DC), `EACH_QUORUM`, `ALL`.

> **Code:** [`quorum/QuorumConfig`](src/main/java/com/sysdesign/cap/quorum/QuorumConfig.java)

---

## 6. PACELC in Practice: The Latency Cost

A write that needs k acknowledgements finishes when the **k-th fastest** replica answers. With replicas in the same AZ (1 ms), another AZ (3 ms) and another region (120 ms):

| Acks waited for | Write latency |
|---|---|
| 1 (local only) | 1 ms |
| 2 (quorum within the region) | 3 ms |
| 3 (all, including the remote region) | **120 ms** |

This is the real design question for multi-region systems:

| Pattern | Consistency | Write latency | Example |
|---|---|---|---|
| Single primary region, async replicas elsewhere | Strong in the primary, stale elsewhere | Low (for users near the primary) | Most RDBMS setups, Aurora Global |
| Regional quorum (`LOCAL_QUORUM`) + async cross-region | Strong within a region, eventual across | Low | Cassandra multi-DC |
| Global consensus | Strong everywhere | Cross-region RTT per write | Spanner, CockroachDB |
| Multi-primary + conflict resolution | Eventual | Lowest | DynamoDB Global Tables (LWW) |
| Home region per user/tenant | Strong per user | Low for the user's region | Data partitioned by geography |

> **Code:** [`pacelc/ReplicationLatencyModel`](src/main/java/com/sysdesign/cap/pacelc/ReplicationLatencyModel.java)

---

## 7. Beyond Databases

CAP applies to any replicated state, not only databases:

| Component | Typical choice | What it means for you |
|---|---|---|
| **Kafka** | Configurable. `acks=all` + `min.insync.replicas=2` + `unclean.leader.election.enable=false` is CP-like | When fewer than 2 replicas are in sync, producers get errors instead of losing data |
| **Redis Sentinel / Cluster** | AP-ish | Async replication: a failover can lose acknowledged writes. Don't rely on it for locks that must be correct (Module 07) |
| **Eureka** (service discovery) | AP | Self-preservation mode keeps serving possibly stale registrations |
| **Consul / etcd / ZooKeeper** | CP | Minority nodes refuse writes; used for locks, leader election, config |
| **DNS** | AP | Stale records until TTL expires |
| **CDN / caches** | AP | Stale content until invalidation or TTL |
| **Microservices with their own DBs** | Usually AP across services | Use sagas and eventual consistency (Module 07); a distributed transaction would make the whole chain CP and fragile |

---

## 8. Common Misconceptions

| Myth | Reality |
|---|---|
| "Pick 2 of 3" | P is not optional in a distributed system. You choose C or A **only during a partition**. |
| "CAP consistency = ACID consistency" | CAP-C is linearizability (recency). ACID-C is about invariants and constraints. |
| "Our system is CA" | Only true for a single node. Two nodes over a network are subject to partitions. |
| "AP means no consistency" | AP systems are usually *eventually* consistent, and can offer session guarantees (read-your-writes). |
| "CP means always unavailable during failures" | Only the minority side is unavailable. A 5-node CP cluster survives 2 node failures. |
| "A system is either CP or AP" | Many are tunable per request (Cassandra, DynamoDB, MongoDB, Kafka). |
| "Partitions are rare, so ignore them" | Long GC pauses, overloaded nodes and asymmetric network failures all look like partitions. |

---

## 9. How to Decide

```
Is it OK to briefly return an error or wait during a failure?
  ├── No → AP. Then: how will conflicts be resolved? (LWW? merge? CRDT?)
  └── Yes → Would stale or conflicting data violate a business invariant
            (money, stock, uniqueness, locks)?
              ├── Yes → CP (quorum/consensus). Then: how many failures must it survive? → cluster size
              └── No  → AP / EL. Prefer lower latency.

No partition: how much latency can each write afford?
  → decide sync vs async replication, and same-region vs cross-region quorum (ELC).
```

Write the choice down in an ADR (Module 16) per data type: "Inventory: CP, LOCAL_QUORUM, accept errors when 2 of 3 replicas in the region are down."

---

## 10. Java / Spring Toolkit

| Need | Tool / setting |
|---|---|
| Cassandra consistency per query | DataStax Java driver: `SimpleStatement.setConsistencyLevel(ConsistencyLevel.LOCAL_QUORUM)`; Spring Data Cassandra `@Consistency` |
| MongoDB | `WriteConcern.MAJORITY`, `ReadConcern.MAJORITY`, `ReadPreference.primary()` / `secondaryPreferred()` |
| DynamoDB | `ConsistentRead=true` on `GetItem` (strong reads in a region) |
| Kafka (CP-like) | `acks=all`, `min.insync.replicas=2`, `enable.idempotence=true` |
| CP coordination | etcd (jetcd), ZooKeeper (Apache Curator), Consul |
| Leader election in Spring | Spring Integration `LockRegistryLeaderInitiator`, Curator `LeaderLatch` |
| Testing partitions | Toxiproxy + Testcontainers, Jepsen-style tests, Chaos Mesh |

---

## 11. Code Examples

| Package | Scenario |
|---|---|
| [`cluster`](src/main/java/com/sysdesign/cap/cluster) | 5-node replicated KV store with network partitions; CP (majority quorum) vs AP (serve and reconcile with LWW) |
| [`quorum`](src/main/java/com/sysdesign/cap/quorum) | N/W/R quorum math: overlap, failures tolerated, split-brain prevention |
| [`pacelc`](src/main/java/com/sysdesign/cap/pacelc) | Write latency vs number of acks across AZs and regions |

### Run it

From `01-fundamentals/`:

```bash
mvn test -pl cap-and-pacelc
java -cp cap-and-pacelc/target/classes com.sysdesign.cap.CapDemo
```

---

## 12. Interview Questions

1. **Explain CAP. Why can't you choose CA?**
   During a partition a node must either answer (possibly stale → A) or refuse (→ C). Partitions are unavoidable in a distributed system, so "CA" only describes single-node systems.

2. **What does PACELC add?**
   The trade-off that exists without failures: strong consistency costs latency on every request because you wait for replicas.

3. **Is MongoDB CP or AP?**
   With the default primary reads and majority write concern it behaves CP: the minority side can't elect a primary and rejects writes. Reading from secondaries makes reads stale (AP/EL-like). It is configurable.

4. **Design a shopping cart that never rejects "add to cart" during a failure.**
   AP store (DynamoDB/Cassandra), store cart items as a set, and merge concurrent versions (union, or an OR-Set CRDT) instead of LWW, so no item is lost.

5. **Why does a 4-node cluster tolerate no more failures than a 3-node one?**
   The majority of 4 is 3, so it tolerates 1 failure, the same as 3 nodes. A 2|2 split leaves no majority at all.

6. **With N=3, which W and R give strong reads? Which favors write availability?**
   Any W+R > 3: (2,2), (3,1), (1,3). W=1, R=3 accepts writes with 2 nodes down but needs all 3 for reads.

7. **Your payment service is multi-region. How do you keep balances correct?**
   Make balances CP: one home region per account (writes go there), or a globally consistent database (Spanner/CockroachDB), and accept cross-region latency for those writes. Keep read-mostly data (catalog, history) AP and local.

8. **What happens with Redis-based locks during a failover?**
   Redis replication is asynchronous; a lock acquired on the old primary may not have reached the replica that gets promoted, so two clients can hold the "same" lock. For correctness-critical locks use a CP store (etcd/ZooKeeper) or fencing tokens.

9. **Why is last-write-wins dangerous?**
   It silently discards concurrent updates, and with wall-clock timestamps clock skew can make an older write win.

---

## 13. References

- Eric Brewer, *CAP Twelve Years Later: How the "Rules" Have Changed*, IEEE Computer, 2012
- Seth Gilbert & Nancy Lynch, *Brewer's Conjecture and the Feasibility of Consistent, Available, Partition-Tolerant Web Services*, 2002
- Daniel Abadi, *Consistency Tradeoffs in Modern Distributed Database System Design* (PACELC), IEEE Computer, 2012
- DeCandia et al., *Dynamo: Amazon's Highly Available Key-value Store*, SOSP 2007
- Martin Kleppmann, *Designing Data-Intensive Applications*, chapters 5 and 9; and *Please stop calling databases CP or AP* (blog)
- Kyle Kingsbury, Jepsen analyses: https://jepsen.io/analyses
