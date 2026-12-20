# Module 07 – Distributed Systems

How independent machines cooperate when clocks disagree, messages get lost and nodes pause or crash: how to order events (clocks), name things without a central counter (unique ids), make retries safe (idempotency), agree on one answer (consensus), pick one node to act (leader election), protect a shared resource (distributed locks), and change data in several places (two-phase commit and sagas).

This module is **notes only**: each topic has a `README.md` with the concept, worked scenarios, trade-offs, anti-patterns, short Java / Spring snippets, a design checklist and interview questions. There is no Maven build here yet.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [Consensus (Raft)](consensus-raft) | Explain elections, log replication and quorums; size and place a cluster; predict behaviour in a partition |
| 2 | [Leader Election](leader-election) | Use leases safely, choose timings and survive a paused leader |
| 3 | [Saga Pattern](saga-pattern) | Design steps and compensations; choose choreography or orchestration; handle missing isolation |
| 4 | [Two-Phase Commit](two-phase-commit) | Explain prepare/commit and blocking; know where 2PC fits and how to resolve in-doubt transactions |
| 5 | [Idempotency](idempotency) | Make APIs and consumers safe to retry, including concurrent duplicates and external calls |
| 6 | [Distributed Locks](distributed-locks) | Decide whether you need a lock; use Redisson and ShedLock correctly; add fencing |
| 7 | [Unique ID Generation](unique-id-generation) | Choose between sequences, UUIDv4/v7 and Snowflake |
| 8 | [Clocks and Ordering](clocks-and-ordering) | Use Lamport, vector and hybrid clocks; avoid bugs caused by clock skew |

**Suggested order:** 8 → 7 → 5 → 1 → 2 → 6 → 4 → 3. Time and identity first, then safe retries, then agreement and what is built on it, ending with transactions across services.

## The problems underneath

| Fact | Consequence | Covered in |
|---|---|---|
| A timeout does not tell you whether the request was executed | Retry, and make retries harmless | Idempotency |
| A slow node looks the same as a dead one | Use leases and majorities, never "it must be dead" | Consensus, Leader Election |
| A process can pause at any line of code | A lock or leadership may be gone already: fence at the resource | Distributed Locks, Leader Election |
| Clocks differ between machines | Order by version or causality, not by timestamp | Clocks and Ordering, Unique ID Generation |
| Services do not share a database transaction | Compensate, or pay for atomic commit | Saga Pattern, Two-Phase Commit |

## Choosing a tool

```
Must data in several places change together?
├─ same database possible? ───────────────► one local transaction
├─ database + message? ───────────────────► transactional outbox (module 06)
├─ shards of one distributed database? ───► its built-in 2PC
└─ different services? ───────────────────► saga + idempotent steps

Must only one process act?
├─ a constraint or conditional update can enforce it? ──► use that, no lock
├─ a scheduled job, once per run? ──────────────────────► ShedLock
├─ a short critical section? ───────────────────────────► distributed lock (+ fencing if correctness matters)
└─ a continuous role? ──────────────────────────────────► leader election (+ fencing or idempotent work)
```

Three rules hold throughout: **coordinate as little as possible**, **make every retried operation idempotent**, and **let the resource itself reject stale writers**.

## Related modules

- [CAP and PACELC](../01-fundamentals/cap-and-pacelc) and [Consistency Models](../01-fundamentals/consistency-models): the guarantees these mechanisms provide
- [Replication](../05-databases/replication) and [Transactions and Isolation](../05-databases/transactions-and-isolation): the single-system versions of these problems
- [Delivery Semantics](../06-messaging-and-streaming/delivery-semantics) and [Transactional Outbox](../06-messaging-and-streaming/transactional-outbox): the messaging side of sagas and idempotency
- [Distributed Cache with Redis](../04-caching/distributed-cache-redis): a runnable lock with fencing
