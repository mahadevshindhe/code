# Distributed Locks

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A distributed lock gives one process at a time access to a resource when the competing processes run on different machines. `synchronized` and `ReentrantLock` work only inside one JVM, so as soon as a service has two replicas, the lock has to live somewhere shared.

### Ask first: efficiency or correctness?

| Purpose | If two processes hold it at once | What you need |
|---|---|---|
| **Efficiency** | Work is done twice: wasted CPU, a duplicate report | A simple lock (Redis, ShedLock) is enough |
| **Correctness** | Data is corrupted or money is lost | Consensus-backed lock **plus fencing**, or better, no lock: a database constraint |

This distinction, from Martin Kleppmann, decides everything else.

### What a lock needs

1. **Mutual exclusion:** one holder at a time, within the limits described below.
2. **No permanent deadlock:** a crashed holder's lock is released, through a lease (TTL) or a session.
3. **Ownership:** only the holder can release it.
4. **Fault tolerance:** the lock service itself survives a node failure.

### Why it is harder than a local lock

In one JVM a thread and its lock die together. Across machines the holder can be paused or cut off while the lock service sees only silence. The TTL then expires and someone else enters, **while the first holder is still running**. No lock service can prevent this; only the protected resource can.

## 2. Why It Matters for an Architect

- **It is often the wrong tool.** A unique constraint, an atomic `UPDATE` or a partitioned queue usually solves the problem with fewer failure modes.
- **It serializes work.** At 50 ms per critical section, one lock allows 20 operations per second regardless of the number of servers.
- **The lock service becomes critical infrastructure.** Decide what happens when it is unavailable: stop, or continue unprotected.
- **Redis locks are fine for efficiency, not for correctness,** because replication is asynchronous and a failover can lose the lock.

## 3. Alternatives to Try First

| Goal | Without a distributed lock |
|---|---|
| Don't create the same thing twice | `UNIQUE` constraint, [idempotency key](../idempotency) |
| Don't oversell stock | `UPDATE stock SET qty = qty - 1 WHERE id = ? AND qty > 0` |
| Don't lose concurrent edits | Optimistic locking (`@Version`) |
| Share jobs among workers | `SELECT … FOR UPDATE SKIP LOCKED` |
| Process one entity's events in order | Kafka partition keyed by the entity id |
| Run continuous work on one node | [Leader election](../leader-election) |

```sql
-- Job queue: each worker takes different rows, no lock service involved.
SELECT id, payload FROM job
 WHERE status = 'NEW'
 ORDER BY id
 LIMIT 10
   FOR UPDATE SKIP LOCKED;
```

## 4. Implementations

| Store | Mechanism | Released on crash | Fencing token | Notes |
|---|---|---|---|---|
| **Database row** | `SELECT … FOR UPDATE` | Connection drops, transaction rolls back | Add a counter column | Holds a connection for the whole duration |
| **PostgreSQL advisory lock** | `pg_try_advisory_lock(key)` or the `_xact_` variant | Session or transaction ends | No | Session locks break with PgBouncer transaction pooling; prefer `_xact_` |
| **Database lease table** | Row with `expires_at` | Lease expires | Easy to include | Works across pools; used by ShedLock and `JdbcLockRegistry` |
| **Redis** | `SET key token NX PX ttl` | TTL | Separate `INCR` (same durability limits) | Very fast; can be lost on failover |
| **ZooKeeper** | Ephemeral sequential node | Session expires | Yes: `zxid` or sequence number | Fair ordering; watch only the predecessor |
| **etcd** | Key with a lease | Lease expires | Yes: key revision | Raft-backed |
| **Consul** | Session + KV acquire | Session is invalidated | Yes: `ModifyIndex` / `LockIndex` | `lock-delay` adds a safety gap |

## 5. Scenario: Getting the Redis Lock Right

```
SET lock:invoice:42 7c1e… NX PX 10000       → OK (acquired) or nil (someone else has it)
```

Each part matters:

| Detail | Without it |
|---|---|
| `NX` and `PX` in **one** command | A crash between `SETNX` and `EXPIRE` leaves a lock that never expires |
| A **random value** per acquisition | A slow holder deletes the lock of the *next* holder |
| **Compare and delete** in one script | Another process can acquire between the `GET` and the `DEL` |

```lua
-- Release: delete only if the lock is still mine.
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
end
return 0
```

A working version, with fencing, is in [Distributed Cache with Redis](../../04-caching/distributed-cache-redis#5-scenario-distributed-lock-and-fencing).

### Failover can break it

1. A acquires the lock on the primary, which replies `OK`.
2. The primary crashes before replicating the key.
3. A replica is promoted and knows nothing of the lock.
4. B acquires the same lock. Both A and B hold it.

**Redlock** tries to fix this by acquiring the lock on a majority of five *independent* Redis primaries. Kleppmann's criticism: it still depends on bounded clock drift and pauses, and provides no fencing token. Salvatore Sanfilippo (Redis' author) disputes how serious this is. Practical conclusion: for efficiency one Redis is enough, and for correctness use a consensus store with fencing. Redlock is an awkward middle ground.

## 6. Scenario: Fencing Tokens

```
Client A: lock granted, token 33 ──── long GC pause ────────────► write(token 33) ✗ rejected
Client B:            (lease expired) lock granted, token 34 ──► write(token 34) ✓
Storage:                                                        highest seen = 34
```

The lock service issues a number that increases with every grant. The resource remembers the highest it has seen and refuses lower ones:

```sql
UPDATE file_metadata SET content_ref = :ref, fence = :token
 WHERE id = :id AND fence <= :token;       -- 0 rows: a newer holder exists, stop
```

`<=` lets the current holder write more than once. A random lock value is **not** a fencing token: it shows ownership but not order.

If the resource cannot check a token, the lock cannot guarantee correctness, whichever lock service you use.

## 7. Scenario: Choosing the TTL

| TTL | Effect |
|---|---|
| Too short | Expires during normal work; two holders |
| Too long | After a crash everyone waits |

- **Fixed TTL:** set well above the worst-case duration. Suits short, predictable work.
- **Renewal (watchdog):** short TTL extended while the holder lives. Suits work of unknown length. Redisson renews a 30 s lease every 10 s by default, but **only if you do not pass an explicit lease time**. A holder that is alive but stuck keeps the lock forever.
- Whichever you choose, put timeouts on calls inside the critical section so they cannot outlast the lease.

**Waiting:** use a bounded wait with back-off and jitter. Never spin. Pub/sub or watches avoid polling.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Store | Redis: fast, probably already there, unsafe on failover | etcd / ZooKeeper: safe, slower, more to run |
| | Database: no new system, transactional | Adds load and connections to the database |
| Granularity | Coarse lock: simple, low concurrency | Per-entity locks: parallel, risk of deadlock when taking several |
| When the lock service is down | Fail closed: correct, work stops | Fail open: work continues, duplicates possible |
| Style | Pessimistic lock: good under heavy contention | Optimistic version check: no lock, retries under contention |

When taking several locks, always take them **in the same order** to avoid deadlock.

## 9. Anti-patterns

- **A lock where a unique constraint would do.**
- **No TTL,** or `SETNX` and `EXPIRE` as two commands.
- **Releasing with a plain `DEL`,** or calling `unlock()` without having acquired.
- **Relying on a lock for correctness without fencing.**
- **Committing after unlocking.** With `@Transactional` outside and `unlock()` inside the method, the lock is released *before* the commit and the next holder reads old data. Take the lock outside the transaction.
- **Slow remote calls while holding the lock.**
- **One global lock** for independent entities.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Scheduled job on one replica per run | **ShedLock** (`@SchedulerLock`) over JDBC, Redis, Mongo and others |
| General Redis locks | **Redisson** `RLock`; `RFencedLock` returns a token |
| Spring abstraction | Spring Integration `LockRegistry`: `JdbcLockRegistry`, `RedisLockRegistry`, `ZookeeperLockRegistry` |
| ZooKeeper | Curator `InterProcessMutex`, `InterProcessSemaphoreV2` |
| etcd | `jetcd` `Lock` client |
| Row locks with JPA | `@Lock(LockModeType.PESSIMISTIC_WRITE)` |

### ShedLock

```java
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "10m")
class SchedulingConfig {
    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()                       // one clock: the database's
                .build());
    }
}

@Component
class InvoiceJob {
    @Scheduled(cron = "0 0 2 * * *")
    @SchedulerLock(name = "nightlyInvoices", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    void run() { /* … */ }
}
```

- `lockAtMostFor` is the safety net for a crash. Set it well above the longest run; if a run exceeds it, a second one can start.
- `lockAtLeastFor` keeps a very quick job from running again on a node whose clock is slightly behind.
- ShedLock **skips** a run when the lock is taken. It does not queue it, and it is not a distributed scheduler.

### Redisson

```java
RLock lock = redisson.getLock("invoice:" + invoiceId);
if (!lock.tryLock(2, TimeUnit.SECONDS)) {       // wait up to 2 s; no lease time, so the watchdog renews
    throw new InvoiceBusyException(invoiceId);
}
try {
    invoiceService.recalculate(invoiceId);      // @Transactional: commits before we unlock
} finally {
    if (lock.isHeldByCurrentThread()) {         // the lease may have been lost in the meantime
        lock.unlock();
    }
}
```

## 11. Design Checklist

- [ ] Constraint, atomic update, queue or partitioning considered first
- [ ] Purpose stated: efficiency or correctness
- [ ] For correctness: consensus-backed store and fencing checked by the resource
- [ ] TTL or session set, with renewal if the duration is unpredictable
- [ ] Release verifies ownership; acquisition waits for a bounded time
- [ ] Transaction commits before the lock is released
- [ ] Behaviour defined for when the lock service is down
- [ ] Metrics: wait time, hold time, failed acquisitions, expired leases

---

## 12. Interview Questions

1. **How do you implement a lock with Redis?**
   `SET key randomValue NX PX ttl`, and release with a script that deletes only if the value matches. Renew for long work.

2. **Is a Redis lock safe?**
   Safe enough to avoid duplicate work. Not for correctness: asynchronous replication can lose the lock on failover, and the lease can expire under a paused holder.

3. **What is a fencing token?**
   A number that grows with each lock grant. The resource rejects writes with a lower number than it has seen, which stops a stale holder.

4. **Why does each acquisition need a unique value?**
   So that a holder whose lease expired cannot delete the lock now owned by someone else.

5. **What is the debate about Redlock?**
   Kleppmann argues that it relies on timing assumptions and lacks fencing, so it is unsuitable for correctness. Sanfilippo argues that the assumptions are reasonable. Most designs choose a single Redis or a consensus store.

6. **How do you keep a `@Scheduled` job from running on all replicas?**
   ShedLock, a Kubernetes `CronJob`, or Quartz in clustered mode. Keep the job idempotent.

7. **How would you prevent double booking of a seat?**
   With `UNIQUE (show_id, seat_id)` or a conditional update, not a lock. Add a short reservation with an expiry for the checkout period.

8. **What goes wrong with `@Transactional` plus a lock inside the method?**
   The proxy commits after the method returns, so the lock is released before the data is visible. Lock outside the transactional method.

9. **ZooKeeper or Redis for locks?**
   ZooKeeper is consensus-backed, releases on session loss and gives ordering usable as a fencing token. Redis is faster and simpler but weaker.

---

## 13. References

- Martin Kleppmann, *How to do distributed locking* (2016)
- Salvatore Sanfilippo, *Is Redlock safe?* (2016)
- Redis documentation, *Distributed Locks with Redis*
- Mike Burrows, *The Chubby Lock Service for Loosely-Coupled Distributed Systems* (OSDI 2006): sequencers, the original fencing tokens
- Apache ZooKeeper, *Recipes and Solutions: Locks*
- PostgreSQL documentation, *Advisory Locks* and *SELECT … SKIP LOCKED*
- ShedLock (github.com/lukas-krecan/ShedLock) and Redisson documentation
