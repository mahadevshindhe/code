# Consistency Models

> Status: DONE · Module 01 – Fundamentals · Code: [`src/main/java/com/sysdesign/consistency`](src/main/java/com/sysdesign/consistency)

## 1. Concept

A **consistency model** is a contract between a data store and its clients: **which values may a read return**, given the writes that happened before it?

On a single machine with one copy of the data the answer is simple: the latest write. Once data is **replicated** (replicas, caches, multiple regions, microservices with their own databases), copies disagree for a while, and the model tells you how much disagreement you have to handle.

Stronger models are easier to program against; weaker models are faster, more available and scale better ([CAP and PACELC](../cap-and-pacelc)).

### The spectrum, strongest to weakest

```
 Strict / Linearizable ─▶ Sequential ─▶ Causal ─▶ Session guarantees ─▶ Eventual
   "one copy, real time"                            (RYW, monotonic…)     "converges someday"
 ◀── easier to reason about, slower, less available ──┼── faster, more available, more app logic ──▶
```

| Model | Guarantee | Cost | Examples |
|---|---|---|---|
| **Linearizable** (strong) | Behaves like a single copy. Once a write completes, every later read (by anyone) sees it | Consensus/quorum on every op, cross-node latency, unavailable on minority side | etcd, ZooKeeper (writes), Spanner, single-leader DB reading from the leader |
| **Sequential** | All clients see operations in the **same** order, consistent with each client's own order, but not necessarily real time | Still needs global ordering | ZooKeeper reads (without `sync`) |
| **Causal** | Operations that are causally related (B saw A) are seen in that order by everyone. Concurrent ones may be seen in any order | Track dependencies (version vectors) | MongoDB causal sessions, COPS, some CRDT stores |
| **Session guarantees** | Per client: read-your-writes, monotonic reads, monotonic writes, writes-follow-reads | Session token, sticky routing | Cosmos DB "Session", MongoDB sessions |
| **Bounded staleness** | Reads lag by at most K versions or T seconds | Replicas must track lag | Cosmos DB, DynamoDB global tables (in practice) |
| **Eventual** | If writes stop, all replicas eventually return the same value. Anything may be read meanwhile | Cheapest | DNS, Cassandra `ONE`, async read replicas, caches |

**Linearizability vs serializability:** linearizability is about a *single object* in *real time* (recency). Serializability is about *transactions* over many objects (isolation: the result equals some serial order). **Strict serializability** = both (Spanner, FoundationDB). Isolation levels are covered in Module 05.

---

## 2. Why It Matters for an Architect

- Most user-facing bugs in distributed systems are consistency bugs: "I saved it and it's gone", "the comment appeared before the post", "two people booked the same seat", "my balance went negative".
- The data store's model has to match the **business invariant**. Choose the weakest model that keeps the invariant true; it buys latency and availability.
- Microservices make **eventual consistency the default** between services. You need patterns (outbox, sagas, idempotency, session guarantees) to make that acceptable to users.

| Requirement | Minimum model |
|---|---|
| No overselling the last item, unique usernames, money transfers | Linearizable (or a serializable transaction on one database) |
| "I just updated my profile and must see the change" | Read-your-writes |
| Comment threads, chat messages (replies after the message they answer) | Causal |
| Feed, timeline, a page refreshed by one user | Monotonic reads |
| Like counts, view counts, recommendations | Eventual |
| Product catalog, search index | Eventual (bounded staleness is fine) |

---

## 3. Client-Centric (Session) Guarantees

Users usually don't care whether **all** replicas agree. They care that **their own** experience makes sense. These four guarantees (from the Bayou project) give that over an eventually consistent store:

| Guarantee | Without it, the user sees… | Typical fix |
|---|---|---|
| **Read-your-writes** | Posts a comment, refreshes, the comment is gone | Read from the leader after a write, or require a replica at ≥ your write's position |
| **Monotonic reads** | Refreshes twice: new data, then old data ("time travel") | Stick to one replica, or require a replica at ≥ the last position you read |
| **Monotonic writes** | Two edits applied in the wrong order | Route a user's writes through one leader / partition |
| **Writes-follow-reads** | A reply stored before the post it answers | Carry the read's version with the write (causal) |

### The scenario (from the code)

Leader + 2 replicas; replica 0 has caught up, replica 1 lags; the load balancer alternates between them:

```
Eventual : read 1 = Alice Smith   (replica-0, position 2)
           read 2 = Alice         (replica-1, position 1)   <- went back in time
Session  : read 1 = A. Smith      (leader, position 3)
           read 2 = A. Smith      (leader, position 3)       <- own write, never older
```

The session client keeps a **session token**: the highest log position it has written or read. A replica may answer only if it has applied at least that position; otherwise the read goes to the leader. In a web app the token goes in a cookie or header. This is how MongoDB causal consistency sessions (`operationTime`/`clusterTime`) and Cosmos DB session tokens work. PostgreSQL equivalent: compare `pg_last_wal_replay_lsn()` on the replica with the LSN returned after the write.

> **Code:** [`session/ReplicatedLog`](src/main/java/com/sysdesign/consistency/session/ReplicatedLog.java), [`session/SessionClient`](src/main/java/com/sysdesign/consistency/session/SessionClient.java)

---

## 4. Detecting Concurrent Writes: Version Vectors

With multiple writers (multi-leader, leaderless, offline clients), you need to tell whether write B **saw** write A (B replaces A) or whether they were **concurrent** (a conflict: overwriting loses data).

Timestamps can't do that (clock skew; and they can't express "didn't see"). **Version vectors** can: one counter per node.

```
base  = {n1:1}
left  = {n1:2}          base vs left  → BEFORE      (left saw base: safe to overwrite)
right = {n1:1, n2:1}    left vs right → CONCURRENT  (neither saw the other: keep both, merge)
merge = {n1:2, n2:1}
```

| Comparison | Meaning | Action |
|---|---|---|
| A BEFORE B | B saw A | Keep B |
| EQUAL | Same version | Nothing to do |
| CONCURRENT | Independent updates | Keep both ("siblings") and merge, or ask the user |

Vector clocks (per event) and version vectors (per replica of a value) are close relatives; Lamport clocks give a total order but cannot detect concurrency. More in Module 07, Clocks and Ordering.

> **Code:** [`vectorclock/VersionVector`](src/main/java/com/sysdesign/consistency/vectorclock/VersionVector.java)

---

## 5. Converging Without Conflicts: CRDTs

**Conflict-free Replicated Data Types** are data structures whose merge is commutative, associative and idempotent, so replicas can merge **in any order, any number of times**, and always reach the same state with nothing lost. This is **strong eventual consistency**.

| CRDT | Use case | How |
|---|---|---|
| **G-Counter** | Likes, views | One slot per replica; value = sum; merge = max per slot |
| **PN-Counter** | Stock adjustments, votes | Two G-Counters (increments − decrements) |
| **G-Set / 2P-Set** | Tags, blocked users | Grow-only / add-then-remove-once |
| **OR-Set** | Shopping cart, membership | Each add has a unique tag; remove deletes only observed tags ("add wins") |
| **LWW-Register** | Profile field | Highest timestamp wins (simple, but drops concurrent writes) |
| **RGA / sequence CRDTs** | Collaborative text editing | Ordered elements with unique ids (Automerge, Yjs) |

From the code, the cart that last-write-wins broke in the [CAP example](../cap-and-pacelc):

```
OR-Set cart after merge: A=[pen, lamp] B=[pen, lamp]   (pen kept, unlike last-write-wins)
G-Counter likes after merge: 200                        (merged twice, still correct)
```

Limits: CRDTs **cannot enforce global invariants** such as "stock ≥ 0" or "username is unique". Those need coordination (CP).

> **Code:** [`crdt/GCounter`](src/main/java/com/sysdesign/consistency/crdt/GCounter.java), [`crdt/OrSet`](src/main/java/com/sysdesign/consistency/crdt/OrSet.java)

---

## 6. Consistency Inside One Database: Lost Updates and Optimistic Locking

You don't need replication to get consistency bugs. The classic **lost update** (read-modify-write race):

```
T1: read balance = 100          T2: read balance = 100
T1: write 100 + 50 = 150
                                T2: write 100 + 30 = 130   ← T1's +50 is lost
```

| Fix | How | When |
|---|---|---|
| **Optimistic locking** | `version` column; `UPDATE … WHERE id = ? AND version = ?`; 0 rows → retry | Low contention (most web apps). JPA `@Version` |
| **Pessimistic locking** | `SELECT … FOR UPDATE` | High contention, short transactions. JPA `@Lock(PESSIMISTIC_WRITE)` |
| **Atomic update** | `UPDATE account SET balance = balance + 50` | Simple arithmetic: best option when possible |
| **Serializable isolation** | DB detects the conflict and aborts one transaction | Complex invariants across rows |

From the code:
```
Without version check: balance = 130 (expected 180, +50 lost)
With @Version: second update rejected -> row acct-2 changed: expected version 0, found 1
After reload + retry: balance = 180
```

Optimistic locking also protects **long "conversations"**: the version travels to the browser (an `ETag` / `If-Match` header in REST) and comes back on the update, so two users editing the same record don't overwrite each other.

> **Code:** [`optimistic/VersionedRepository`](src/main/java/com/sysdesign/consistency/optimistic/VersionedRepository.java)

---

## 7. Consistency Between Microservices

Each service owns its database, so there is no shared transaction. Consistency across services is **eventual** by design; these patterns make it reliable:

| Problem | Pattern | Module |
|---|---|---|
| Update the DB **and** publish an event atomically | Transactional outbox + CDC (Debezium) | 06 |
| Multi-step business transaction (order → payment → stock) | Saga with compensations | 07 |
| Duplicate messages (at-least-once delivery) | Idempotent consumers, idempotency keys | 07 |
| Read model lags behind the write model | CQRS + show "processing" states in the UI, read-your-writes | 08 |
| Stale cached data | Cache invalidation on events, TTLs | 04 |
| Out-of-order events | Per-key ordering (Kafka partition by aggregate id), version checks | 06 |

**UX is part of the design:** "Your order has been received" (accepted, async) instead of "Your order is confirmed" (needs strong consistency). Many "consistency requirements" disappear when the UI is honest about what's pending.

---

## 8. Cache Consistency

A cache is a replica with its own model, usually eventual:

| Strategy | Consistency | Risk |
|---|---|---|
| TTL only | Stale up to the TTL | Simple; fine for catalogs |
| Invalidate on write (cache-aside) | Short staleness window | Race: a concurrent reader can repopulate the old value; mitigate with short TTLs or versioned keys |
| Write-through | Cache updated in the write path | Write latency; partial failures |
| Event-driven invalidation (CDC → cache) | Eventual, ordered per key | More infrastructure |

Details in Module 04.

---

## 9. Choosing a Model: Checklist

- [ ] What invariant breaks if a read is stale? (money, stock, uniqueness → strong)
- [ ] Who must see a write immediately: everyone, or only the writer? (often only the writer → read-your-writes)
- [ ] Can the same data be written concurrently in two places? (→ version vectors, CRDTs or a single leader)
- [ ] How is a conflict resolved, and is losing a write acceptable? (LWW drops writes silently)
- [ ] How stale can it be, in seconds? Is that monitored (replica lag metric)?
- [ ] What does the UI show while data is pending?

---

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Optimistic locking | JPA `@Version`, Spring Data `OptimisticLockingFailureException` + `@Retryable` |
| Pessimistic locking | `@Lock(LockModeType.PESSIMISTIC_WRITE)`, `SELECT … FOR UPDATE SKIP LOCKED` |
| HTTP concurrency control | `ETag` / `If-Match` → `412 Precondition Failed`; Spring `ShallowEtagHeaderFilter` |
| Read-your-writes with replicas | `AbstractRoutingDataSource` + "recently wrote" flag; LSN check (PostgreSQL) |
| MongoDB causal sessions | `ClientSessionOptions.builder().causallyConsistent(true)` |
| Cassandra | Per-query `ConsistencyLevel`; LWT `IF` conditions for compare-and-set |
| CRDTs | Akka/Pekko Distributed Data, Redis Enterprise Active-Active, Automerge (JVM bindings) |
| Outbox / CDC | Spring Modulith events, Debezium |

---

## 11. Code Examples

| Package | Scenario |
|---|---|
| [`session`](src/main/java/com/sysdesign/consistency/session) | Leader + lagging replicas; eventual reads going back in time vs session tokens for read-your-writes and monotonic reads |
| [`vectorclock`](src/main/java/com/sysdesign/consistency/vectorclock) | Version vectors: BEFORE / AFTER / EQUAL / CONCURRENT and merge |
| [`crdt`](src/main/java/com/sysdesign/consistency/crdt) | G-Counter (likes across regions), OR-Set (cart that keeps concurrent adds; add wins over remove) |
| [`optimistic`](src/main/java/com/sysdesign/consistency/optimistic) | Lost update vs `@Version`-style compare-and-set with reload and retry |

### Run it

From `01-fundamentals/`:

```bash
mvn test -pl consistency-models
java -cp consistency-models/target/classes com.sysdesign.consistency.ConsistencyDemo
```

---

## 12. Interview Questions

1. **What is the difference between strong and eventual consistency?**
   Strong (linearizable): every read sees the latest completed write, as if there were one copy. Eventual: replicas converge once writes stop, and reads in the meantime can be stale.

2. **Linearizability vs serializability?**
   Linearizability is a recency guarantee for single operations on one object. Serializability is an isolation guarantee for transactions over many objects. Strict serializability gives both.

3. **A user updates their profile and sees the old one on refresh. Why, and how do you fix it?**
   The read went to a lagging replica or a stale cache. Fix with read-your-writes: route the user's reads to the leader for a short time after a write, or use a session token (LSN) so only replicas that have caught up serve the read; invalidate the cache on write.

4. **What are monotonic reads?**
   Once a client has seen a value, it never later sees an older one. Violated when consecutive reads hit replicas with different lag. Fix with sticky routing or a session token.

5. **How do you detect that two writes conflict?**
   Version vectors: if neither vector dominates the other, the writes were concurrent. Timestamps can't detect this.

6. **What is a CRDT? Give an example and a limitation.**
   A data type whose merge is commutative, associative and idempotent, so replicas converge without coordination. Example: G-Counter for likes, OR-Set for carts. Limitation: no global invariants (uniqueness, non-negative stock).

7. **Explain the lost update problem and two ways to prevent it in JPA.**
   Two read-modify-write cycles overlap and one overwrites the other. Prevent it with `@Version` (optimistic: the stale update fails and is retried) or `PESSIMISTIC_WRITE` (`SELECT … FOR UPDATE`). Or use an atomic `UPDATE … SET x = x + ?`.

8. **Which consistency model would you choose for: (a) seat booking, (b) a social feed, (c) a chat thread?**
   (a) Linearizable / serializable for the seat assignment. (b) Eventual with monotonic reads. (c) Causal, so replies never appear before the messages they answer.

9. **How do you keep data consistent across microservices without distributed transactions?**
   Transactional outbox for reliable events, sagas with compensating actions, idempotent consumers, per-aggregate ordering, and a UI that shows pending states.

---

## 13. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, chapters 5 (Replication), 7 (Transactions), 9 (Consistency and Consensus)
- Doug Terry et al., *Session Guarantees for Weakly Consistent Replicated Data* (Bayou), 1994
- Doug Terry, *Replicated Data Consistency Explained Through Baseball*, 2013
- Marc Shapiro et al., *Conflict-free Replicated Data Types*, 2011
- Werner Vogels, *Eventually Consistent*, ACM Queue, 2008
- Jepsen, *Consistency Models* map: https://jepsen.io/consistency
- Azure Cosmos DB consistency levels: https://learn.microsoft.com/azure/cosmos-db/consistency-levels
