# 5. Concurrency and Caching

Both topics are about the same question: how old may the data be when you act on it?

## Lost updates

```text
T1: read 100 ─────── write 110 ── commit
T2:    read 100 ──────────────────────── write 105 ── commit     the 10 is gone
```

`READ COMMITTED`, the default in PostgreSQL and Oracle, allows this. `@Transactional` alone does not prevent it.

| Approach | How | Choose when | Cost |
|---|---|---|---|
| Optimistic | `@Version` in the `WHERE` clause | conflicts are rare (default) | caller must handle the conflict |
| Pessimistic | `SELECT … FOR UPDATE` | conflicts are common, work is short | waiting, deadlocks |
| Atomic SQL | `set balance = balance + :x` | simple arithmetic | bypasses the domain model |
| Serializable | the database detects anomalies | rules span several rows | retries on serialization failure |

### Optimistic locking in practice

- Retry in a **new transaction with a new persistence context**, with a limit and random back-off.
- Do not retry automatically when a person made the decision. Show them the conflict.
- In REST, send the version as an `ETag` and require `If-Match`. A version check only covers a user's think time if the version travels to the client and back.

### Pessimistic locking in practice

- Lock rows in a consistent order to avoid deadlocks.
- Set a lock timeout, and never call a remote service while holding a lock.
- `SKIP LOCKED` turns a table into a work queue for competing workers.

### What row locks miss

**Write skew:** two doctors each see "two on call" and both go off duty. They updated different rows, so neither version check fails. Lock a shared parent row (`OPTIMISTIC_FORCE_INCREMENT` on the aggregate root), use a constraint, or use `SERIALIZABLE`.

## Caching levels

| Level | Scope | Default | Main risk |
|---|---|---|---|
| First (persistence context) | one transaction | always on | memory growth, stale after bulk updates |
| Second | whole application | off | stale after changes made elsewhere |
| Query cache | whole application | off | invalidated by any change to its tables |
| Application cache | your choice (DTOs, Redis) | not applicable | you own invalidation |

Use the second-level cache only when **all** of these hold: read far more than written, changed only through this application, and brief staleness is acceptable. Countries and currencies qualify. Account balances do not.

With several application instances, a local second-level cache is stale on every other instance. Use a distributed provider or short expiry times.

**Before adding a cache:** fix N+1, add the index, use a projection. Caching an avoidable query makes the problem harder to see.

## Discussion questions

1. A DBA corrects a price with SQL, but customers see the old one for an hour. What happened, and what process change prevents it?
2. Stock is oversold during a flash sale despite `@Version`. Where would you look?

**Practise:** [Lab 05](../labs/lab-05-locking/README.md), [Lab 06](../labs/lab-06-caching-batching/README.md). **More detail:** [distributed transactions](../../jpa-and-jta/08-distributed-transactions.md).
