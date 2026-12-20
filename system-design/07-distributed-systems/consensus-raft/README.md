# Consensus (Raft)

> Status: DONE. Notes only, no runnable code.

## 1. Concept

**Consensus** means getting several machines to agree on one value, or on one ordered sequence of values, even when some of them crash or the network drops messages. Once a value is decided, it is never changed and never lost while a majority survives.

The usual way to apply it is the **replicated state machine**: every node runs the same deterministic state machine and consensus keeps their command logs identical. Same log + same start state = same result on every node. etcd, Consul, Kafka KRaft, CockroachDB and RabbitMQ quorum queues all work this way.

**Raft** is a consensus algorithm designed to be understandable. It elects one strong leader, and all writes flow from that leader to the followers.

| Property | Meaning |
|---|---|
| **Safety** | Never returns a wrong answer: no two nodes decide differently, whatever the delays or crashes |
| **Liveness** | Eventually makes progress, but only while a majority can communicate with reasonably stable timing |
| **Fault model** | Crash-recovery: nodes stop and restart, they do not lie. Malicious nodes need Byzantine protocols (PBFT, 3f + 1 nodes) |

The **FLP result** (1985) proves that no deterministic algorithm can guarantee both in a fully asynchronous network with even one crash. Raft keeps safety always and uses randomized timeouts to make liveness very likely.

### Majority quorums

Any two majorities of the same cluster overlap in at least one node, so a new leader's voters always include someone who saw every committed entry.

| Nodes | Majority | Failures tolerated |
|---|---|---|
| 1 | 1 | 0 |
| 3 | 2 | 1 |
| 4 | 3 | 1 (no better than 3, and slower) |
| 5 | 3 | 2 |
| 7 | 4 | 3 |

Use an odd number, normally 3 or 5. Adding voters makes a cluster more fault tolerant, **not** faster: each write needs more acks.

### Building blocks

- **Term:** a number that increases with every election, acting as a logical clock. A node that sees a higher term steps down to follower. Messages with an older term are rejected.
- **Roles:** follower (passive), candidate (asking for votes), leader (handles all writes). At most one leader per term.
- **Log entry:** index + term + command.
- **Commit index:** the highest entry known to be safely stored on a majority.
- **Persistent state:** `currentTerm`, `votedFor` and the log must reach disk (`fsync`) **before** the node answers. A node that forgets its vote can vote twice and elect two leaders.

## 2. Why It Matters for an Architect

- **You will rarely implement it but constantly depend on it.** Kubernetes (etcd), Kafka (KRaft) and most distributed SQL databases stop accepting changes when their quorum is lost.
- **It is the CP choice** ([CAP and PACELC](../../01-fundamentals/cap-and-pacelc)): during a partition the minority side refuses writes.
- **Placement decides real availability.** Three nodes across two zones do not survive the loss of the zone holding two. Use three zones.
- **Every commit costs one majority round trip plus a disk flush.** Within a region that is a few milliseconds; across regions it is tens to hundreds.
- **It is for small, critical data:** leadership, configuration, locks, metadata. High-volume data needs many independent Raft groups, one per shard ("multi-Raft": CockroachDB, TiKV, YugabyteDB).

## 3. Scenario: Electing a Leader

```
          timeout, start election          wins majority
Follower ────────────────────────► Candidate ─────────────► Leader
   ▲                                  │  ▲ │                   │
   │   sees leader or higher term     │  └─┘ split vote:       │
   ├──────────────────────────────────┘      new term          │
   └───────────────────────────────────────────────────────────┘
                        sees higher term
```

1. The leader sends heartbeats (empty `AppendEntries`). Each follower has a randomized election timeout (150–300 ms in the paper).
2. A follower that hears nothing increments its term, votes for itself and sends `RequestVote`.
3. Each node grants **one vote per term**, and only if the candidate's log is at least as up to date as its own: higher last term wins; if equal, the longer log wins. This **election restriction** keeps a node that is missing committed entries from becoming leader.
4. A majority of votes makes it leader, and it sends heartbeats immediately.
5. If votes split, candidates time out and retry. Randomization makes repeated splits unlikely.

Timing rule: `broadcast time ≪ election timeout ≪ mean time between failures`. etcd's defaults (heartbeat 100 ms, election timeout 1000 ms) suit one region; cross-region clusters need higher values.

## 4. Scenario: Replicating a Write

Client sends `SET x=5` to a three-node cluster:

1. Leader appends `(index 8, term 3, SET x=5)` to its log.
2. It sends `AppendEntries` with the new entry **and** the index and term of the entry before it.
3. A follower accepts only if its log contains that previous entry. Otherwise it refuses and the leader retries from an earlier index, overwriting the follower's conflicting tail.
4. With the entry on 2 of 3 nodes, the leader marks it committed, applies it and replies to the client.
5. Followers learn the commit index from the next message and apply the entry too.

The check in step 3 gives the **Log Matching Property**: if two logs hold an entry with the same index and term, the logs are identical up to that point.

**A slow or dead follower does not delay the write** as long as a majority responds.

### A subtle commit rule

A leader may only count replicas to commit entries **from its own term**. An older-term entry can sit on a majority and still be overwritten by a later leader whose last entry has a higher term (Figure 8 in the paper). Older entries become committed indirectly once a current-term entry after them commits. This is why new leaders typically write a no-op entry first.

## 5. Scenario: Network Partition

Five nodes, A is leader in term 4. The network splits into {A, B} and {C, D, E}.

| | Minority {A, B} | Majority {C, D, E} |
|---|---|---|
| Leader | A still believes it leads (term 4) | C wins an election (term 5) |
| Writes | Appended but never committed; clients time out | Committed normally |
| After healing | A sees term 5 and steps down; its uncommitted entries are overwritten | Unchanged |

No acknowledged write is lost. Two nodes *believed* they were leader, but only one could commit.

**A client timeout means "unknown", not "failed".** The entry may still commit, so clients retry with a request id that the state machine deduplicates ([Idempotency](../idempotency)).

## 6. Scenario: Reads That Are Not Stale

Leader A in the partition above would return stale data if it answered reads from local state.

| Read type | How | Cost | Guarantee |
|---|---|---|---|
| **Log read** | Put the read through the log | Full commit | Linearizable |
| **ReadIndex** | Note the commit index, confirm leadership with a heartbeat round, wait until applied | One round trip, no disk write | Linearizable |
| **Lease read** | Leader serves locally while its lease is valid | None | Linearizable only if clock drift is bounded |
| **Follower / serializable read** | Any node answers from local state | None | May be stale |

etcd reads are linearizable by default; `serializable` opts into the cheaper, possibly stale version.

## 7. Operating a Raft Cluster

- **Snapshots and compaction:** logs cannot grow forever. Nodes snapshot their state and drop older entries; a follower that is too far behind receives the snapshot (`InstallSnapshot`).
- **Membership changes:** switching configurations in one step could create two disjoint majorities. Raft uses *joint consensus* or adds/removes one server at a time. Add new nodes as non-voting **learners** first so they catch up without affecting quorum.
- **Pre-vote:** a partitioned node keeps raising its term and would disrupt the cluster on return. Pre-vote makes it check that it could win before incrementing.
- **Check quorum:** a leader that cannot reach a majority steps down by itself.
- **Disk latency is the usual bottleneck.** Slow `fsync` delays heartbeats and causes needless elections. Use SSDs not shared with noisy workloads.
- **Quorum loss is a manual recovery:** restoring from a snapshot or forcing a new cluster can lose recent commits. Rehearse it.

### Raft and its relatives

| Algorithm | Used by | Notes |
|---|---|---|
| **Raft** | etcd, Consul, KRaft, CockroachDB, RabbitMQ quorum queues | Strong leader, contiguous log |
| **Multi-Paxos** | Spanner, Chubby | Same guarantees, underspecified in the original papers, many variants |
| **ZAB** | ZooKeeper | Primary-backup atomic broadcast; epochs play the role of terms |

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Cluster size | 3: fewer acks, tolerates 1 failure | 5: tolerates 2, so you can lose a node during maintenance |
| Placement | One region: fast commits, region is a failure domain | Multi-region: survives a region, every write pays cross-region latency |
| Election timeout | Short: fast failover, false elections under GC or disk stalls | Long: stable, longer write outage |
| Reads | Linearizable: correct, costs a round trip | Stale-tolerant: scales with followers |
| Build vs use | etcd / ZooKeeper / Consul: proven, one more system to run | Embedded Raft library: no extra service, you own the hard operations |

## 9. Anti-patterns

- **Even-sized clusters**, or two-zone deployments expected to survive losing either zone.
- **Using etcd or ZooKeeper as a general database.** They are sized for metadata (etcd's default storage quota is 2 GB).
- **Writing your own consensus algorithm.** The bugs appear only under rare failure interleavings.
- **Disabling `fsync`** for speed: it breaks the safety proof.
- **Treating a timeout as a failed write.**
- **Scaling writes by adding voters.** Shard into more groups instead.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Use a consensus service | `jetcd` (etcd), Apache Curator (ZooKeeper), Spring Cloud Consul / Spring Cloud Zookeeper |
| Embed Raft in a JVM service | Apache Ratis, SOFAJRaft |
| Kafka metadata quorum | KRaft controllers (`controller.quorum.*` settings) |
| Test failure behavior | Testcontainers with several nodes plus Toxiproxy; Jepsen reports for the product you choose |

```java
// Compare-and-set in etcd: create the key only if it does not exist yet.
// createRevision == 0 means "no such key"; exactly one concurrent caller succeeds.
ByteSequence key = ByteSequence.from("/config/primary-region", UTF_8);
ByteSequence value = ByteSequence.from("eu-west-1", UTF_8);

TxnResponse result = client.getKVClient().txn()
        .If(new Cmp(key, Cmp.Op.EQUAL, CmpTarget.createRevision(0)))
        .Then(Op.put(key, value, PutOption.DEFAULT))
        .commit()
        .get(2, TimeUnit.SECONDS);   // a timeout here means "unknown": read the key before retrying

boolean won = result.isSucceeded();
```

## 11. Design Checklist

- [ ] A real need for agreement exists (leadership, locks, metadata), not just replication
- [ ] 3 or 5 voters spread over at least 3 failure domains
- [ ] Behavior of dependents defined for "quorum lost"
- [ ] Dedicated low-latency disks; `fsync` latency monitored
- [ ] Alerts on leader changes, no leader, proposal failures and follower lag
- [ ] Election timeout tuned to the network round trip
- [ ] Snapshots backed up, and quorum-loss recovery rehearsed
- [ ] Clients treat timeouts as unknown and retry idempotently

---

## 12. Interview Questions

1. **What problem does consensus solve?**
   Getting nodes to agree on a value or an ordered log despite crashes and message loss, so that a decision is never contradicted or forgotten while a majority survives.

2. **Walk through a Raft election.**
   A follower's randomized timeout expires, it increments the term, votes for itself and requests votes. Nodes give one vote per term, only to candidates with an up-to-date log. A majority makes it leader.

3. **Why can't there be two leaders in one term?**
   Each needs a majority, any two majorities share a node, and that node votes only once per term and persists its vote.

4. **Can two nodes think they are leader at the same time?**
   Yes, in different terms, after a partition. The old one cannot reach a majority, so it cannot commit. It can serve stale reads unless it confirms leadership first.

5. **When is an entry committed?**
   When the leader has stored an entry from its *current* term on a majority. That also commits everything before it.

6. **Why odd cluster sizes?**
   Four nodes tolerate one failure just like three, but need three acks instead of two.

7. **What happens when a majority is lost?**
   Writes and linearizable reads stop. Stale reads may continue. Service resumes when a majority returns; otherwise recovery is manual.

8. **How does Raft differ from quorum replication in Cassandra?**
   Raft has one leader and one agreed log, so it is linearizable. Dynamo-style quorums have no agreed order, so concurrent writes conflict and must be resolved ([Replication](../../05-databases/replication)).

9. **How do you scale writes beyond one Raft group?**
   Partition the data and run one group per shard, spreading leaders across nodes.

---

## 13. References

- Ongaro, Ousterhout, *In Search of an Understandable Consensus Algorithm* (USENIX ATC 2014)
- Diego Ongaro, *Consensus: Bridging Theory and Practice* (PhD thesis, 2014): pre-vote, leases, membership changes
- raft.github.io, with an interactive visualization
- Fischer, Lynch, Paterson, *Impossibility of Distributed Consensus with One Faulty Process* (1985)
- Leslie Lamport, *Paxos Made Simple* (2001)
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 9 (Consistency and Consensus)
- etcd documentation, *Tuning* and *Disaster recovery*
