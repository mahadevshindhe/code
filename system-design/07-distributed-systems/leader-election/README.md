# Leader Election

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Leader election picks **one** instance out of many identical ones to do a job that must not be done by several at once: running a scheduler, assigning work, accepting writes, polling an outbox. If the leader dies, another instance takes over.

Compare it with neighbouring ideas:

| | Question it answers | Duration |
|---|---|---|
| **Leader election** | Who is in charge? | Long-lived role, held until failure or shutdown |
| **[Distributed lock](../distributed-locks)** | Who may touch this resource now? | Short critical section |
| **[Consensus](../consensus-raft)** | What do we all agree on? | The foundation that makes the other two safe |

A leader is in practice a lock held for a long time and renewed. Most applications implement it with a **lease**.

### Leases

A lease is a lock with an expiry. The leader must renew it periodically; if it crashes, the lease runs out and someone else acquires it. No one has to decide whether the leader is "really" dead, which is impossible to know over a network: a crashed node and a slow one look the same.

```
A: acquire ──renew──renew──renew──✗ crash
                                  │◄── lease duration ──►│
B:   try ✗     try ✗     try ✗     try ✗      try ✗      acquire ✓
                                  │◄──── no leader ─────►│
```

### The two promises, and which one you can keep

- **At least one leader soon** (availability): bounded by the lease duration.
- **At most one leader at any instant** (safety): **cannot be guaranteed by the lease alone.** A leader can pause (GC, VM migration, CPU starvation) past its expiry and continue working without noticing. Protect the work itself with **fencing tokens** or make it idempotent.

## 2. Why It Matters for an Architect

- **It turns a singleton into something highly available.** One replica is a single point of failure; three replicas with an election are not.
- **Failover time is a design parameter.** The gap is roughly the lease duration plus a retry interval. Decide what is acceptable before choosing numbers.
- **Split brain is the expensive failure:** two active leaders means double payouts or diverged data.
- **The election store becomes a dependency.** If it is down, leaders cannot renew and must stop.
- **A leader is a throughput ceiling.** If the work can be partitioned, prefer many owners (Kafka consumer groups, one leader per shard) over one global leader.

## 3. Approaches

| Approach | How it works | Safety | When to use |
|---|---|---|---|
| **Raft / ZAB built in** | Majority vote inside the cluster | Strong: one leader per term | Databases, brokers, control planes |
| **ZooKeeper** | Each candidate creates an ephemeral sequential node; the lowest number leads | Strong store, session-based | ZooKeeper already present |
| **etcd / Consul** | Key attached to a lease or session | Strong store | Cloud-native platforms |
| **Kubernetes `Lease`** | Optimistic update of a Lease object through the API server | Backed by etcd, not fenced by default | Anything already running on Kubernetes |
| **Database row** | `UPDATE … WHERE expires_at < now()` | As good as the database's failover | One relational database, modest requirements |
| **Redis `SET NX PX`** | Key with TTL | Weak: async replication can lose the key on failover | Duplicates are tolerable |
| **Bully / ring algorithms** | Highest id wins by exchanging messages | Not safe under partitions | Teaching; not production |

**Bully algorithm:** a node that notices the leader is gone messages all nodes with higher ids. If none answers, it declares itself leader. A partition gives each side its own leader, which is why real systems require a majority.

**Ring algorithm:** nodes form a logical ring and pass an election message around collecting ids; the highest wins. It has the same weakness.

## 4. Scenario: A Lease in a Database Table

```sql
CREATE TABLE leader_lease (
    role       VARCHAR(64) PRIMARY KEY,
    holder     VARCHAR(128) NOT NULL,
    token      BIGINT       NOT NULL,      -- fencing token, +1 on each change of leader
    expires_at TIMESTAMPTZ  NOT NULL
);

-- Acquire or renew in one atomic statement. A returned row means "you lead".
INSERT INTO leader_lease AS l (role, holder, token, expires_at)
VALUES ('billing', :me, 1, clock_timestamp() + interval '15 seconds')
ON CONFLICT (role) DO UPDATE
   SET holder     = EXCLUDED.holder,
       token      = CASE WHEN l.holder = EXCLUDED.holder AND l.expires_at > clock_timestamp()
                         THEN l.token ELSE l.token + 1 END,
       expires_at = EXCLUDED.expires_at
 WHERE l.holder = EXCLUDED.holder OR l.expires_at <= clock_timestamp()
RETURNING token;
```

- **One clock:** expiry is judged by the database, so differences between application clocks do not matter.
- **Atomic:** the row lock serializes competing candidates; a `SELECT` followed by an `UPDATE` would race.
- **The token** increases whenever leadership changes, ready for fencing.
- `:me` must be unique per process start (host name + random UUID).

## 5. Scenario: The Paused Leader

| Time | Leader A | B | Outcome |
|---|---|---|---|
| 0 s | Acquires lease, token 7 (15 s) | Waiting | |
| 5 s | Starts a 20 s stop-the-world pause | Waiting | |
| 15 s | Still paused | Acquires lease, **token 8** | |
| 18 s | Still paused | Writes with token 8 | Storage records 8 |
| 25 s | Wakes up, believes it leads, writes with token 7 | | **Rejected: 7 < 8** |

Checking `isLeader()` right before writing does not help: the pause can occur between the check and the write. Only the resource that receives the write can reject it:

```sql
UPDATE payout_batch SET status = 'SENT', last_token = :token
 WHERE id = :id AND last_token <= :token;    -- 0 rows updated: you are no longer the leader
```

For downstream systems that cannot check a token (email, third-party APIs), use [idempotency keys](../idempotency).

## 6. Scenario: Renewing Safely

Three settings control behaviour. Kubernetes client defaults in brackets:

| Setting | Meaning |
|---|---|
| **Lease duration** (15 s) | How long others wait before taking over |
| **Renew deadline** (10 s) | The leader gives up if it could not renew within this time |
| **Retry period** (2 s) | Interval between attempts |

Rules:

1. `lease duration > renew deadline > retry period`. The gap between the first two is the safety margin for clock drift and for stopping work.
2. Measure the leader's own deadline with a **monotonic clock** (`System.nanoTime()`), starting from *before* the renewal request was sent.
3. On losing leadership, **stop work first**, then try again. Many controllers simply exit the process and let the platform restart them.
4. On graceful shutdown, stop work and then **release the lease**, so failover during deployments is immediate.
5. Add jitter to retries so candidates do not all hit the store together.

A new leader must also **recover state**: find work that the previous leader left half done and resume or undo it.

## 7. Scenario: ZooKeeper Without a Herd

Each candidate creates `/election/n_` as an **ephemeral sequential** node and gets `n_0001`, `n_0002`, `n_0003`. The lowest leads. If every candidate watched the leader's node, its death would wake them all at once (the *herd effect*). Instead each watches only **the node just before its own**, so one failure wakes one successor. Ephemeral nodes vanish when the session expires, which is the lease mechanism.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Lease duration | Short: quick failover, false failovers on GC pauses and network blips | Long: stable, longer gap without a leader |
| Store | Existing database: no new system | etcd / ZooKeeper: watches and strong semantics, more to operate |
| Scope | One global leader: simple, a bottleneck | Leader per partition: scales, needs assignment and rebalancing |
| Standby | Hot: warmed up, costs resources | Cold: cheap, slower takeover |
| Safety | Fencing: correct, resource must support it | Idempotent work: duplicates harmless, no token plumbing |

## 9. Anti-patterns

- **Assuming `isLeader() == true` means you are the only leader.**
- **Static leadership** (`if hostname ends with -0`) with no failover. It is fine only when a slow manual restart is acceptable.
- **Comparing timestamps from different machines** to decide expiry.
- **Continuing to work when the store is unreachable.** If you cannot renew, stop.
- **Renewing from a thread that stays healthy while the worker is stuck.** The role is held but nothing gets done; tie renewal to worker health.
- **A global leader for partitionable work.**
- **No metric for "who leads"**: you need leader identity, changes per hour and time without a leader.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Spring, any lock store | Spring Integration `LockRegistryLeaderInitiator` with `JdbcLockRegistry`, `RedisLockRegistry` or `ZookeeperLockRegistry` |
| Kubernetes | Fabric8 `LeaderElector` with `LeaseLock`, the official Java client's `LeaderElector`, Spring Cloud Kubernetes leader election |
| ZooKeeper | Curator `LeaderLatch` (hold until closed), `LeaderSelector` (take turns) |
| etcd | `jetcd` `Election` client |
| Only need a job to run once per schedule | ShedLock: simpler than an election ([Distributed Locks](../distributed-locks)) |
| Partitioned ownership | Kafka consumer groups: the broker does the assignment |

```java
// Spring Integration: leadership events backed by a shared lock in the database.
@Configuration
class LeadershipConfig {

    @Bean
    DefaultLockRepository lockRepository(DataSource dataSource) {
        return new DefaultLockRepository(dataSource);          // uses the INT_LOCK table
    }

    @Bean
    JdbcLockRegistry lockRegistry(LockRepository repository) {
        return new JdbcLockRegistry(repository);
    }

    @Bean
    LockRegistryLeaderInitiator leaderInitiator(LockRegistry registry) {
        return new LockRegistryLeaderInitiator(registry, new DefaultCandidate("node-" + UUID.randomUUID(), "outbox-relay"));
    }
}

@Component
class OutboxRelayLifecycle {
    private final OutboxRelay relay;

    OutboxRelayLifecycle(OutboxRelay relay) { this.relay = relay; }

    @EventListener
    void onGranted(OnGrantedEvent event) { relay.start(); }

    @EventListener
    void onRevoked(OnRevokedEvent event) { relay.stop(); }     // must really stop, not just set a flag
}
```

These libraries give you leadership events, not fencing. Duplicates remain possible in the pause scenario, so the relay's consumers must be idempotent.

## 11. Design Checklist

- [ ] A single leader is needed; partitioned ownership considered first
- [ ] Maximum time without a leader agreed, and lease timings derived from it
- [ ] Election store chosen with its own failover behaviour understood
- [ ] Work protected by fencing tokens or idempotency
- [ ] Leader stops when it cannot renew; releases the lease on shutdown
- [ ] New leader recovers half-finished work
- [ ] Metrics: current leader, leadership changes, time without a leader
- [ ] Failure tested: kill, pause (`SIGSTOP`) and network partition

---

## 12. Interview Questions

1. **Why use a lease instead of a plain lock?**
   A crashed holder never releases a plain lock. A lease expires by itself, so failover needs no failure detector or human.

2. **Can a lease guarantee a single leader?**
   No. The holder may pause past the expiry and keep going. The lease limits how often that happens; fencing or idempotency makes it harmless.

3. **What is split brain and how do you prevent it?**
   Two nodes act as leader at once. Elect by majority so only one side of a partition can win, and fence the old leader at the resource.

4. **How do you choose the lease duration?**
   Longer than typical GC pauses and network blips, shorter than the outage the business accepts. Renew several times per lease so one lost request does not cost leadership.

5. **How does Kubernetes do it?**
   Candidates compete to update a `Lease` object. The API server uses `resourceVersion` for optimistic concurrency, so one update wins. The holder renews it and others take over after it expires.

6. **How does ZooKeeper leader election avoid the herd effect?**
   Ephemeral sequential nodes, with each candidate watching only its predecessor.

7. **Why is the bully algorithm unsafe in practice?**
   It treats "no answer" as "dead". Under a partition each side elects its own leader because no majority is required.

8. **A nightly job runs on every replica. Do you need leader election?**
   Usually not. A per-run lock (ShedLock) or a Kubernetes `CronJob` is simpler. Election fits continuous work.

---

## 13. References

- Gray, Cheriton, *Leases: An Efficient Fault-Tolerant Mechanism for Distributed File Cache Consistency* (1989)
- Mike Burrows, *The Chubby Lock Service for Loosely-Coupled Distributed Systems* (OSDI 2006)
- Amazon Builders' Library, *Leader Election in Distributed Systems* (Marc Brooker)
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 8–9
- Apache ZooKeeper, *Recipes and Solutions: Leader Election*
- Kubernetes documentation, *Leases*
- Spring Integration reference, *Leadership Event Handling*
