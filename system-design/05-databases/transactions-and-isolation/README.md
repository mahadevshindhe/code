# Transactions and Isolation

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A **transaction** groups reads and writes into one unit that either happens completely or not at all. **ACID** names the guarantees:

| Letter | Meaning | How engines provide it |
|---|---|---|
| **A**tomicity | All writes commit or none do | Undo log / rollback segments; WAL replay on crash |
| **C**onsistency | Invariants (constraints, FKs, checks) hold before and after | Mostly the application's job, helped by constraints |
| **I**solation | Concurrent transactions don't see each other's partial work | Locks and/or MVCC, per isolation level |
| **D**urability | Committed data survives a crash | WAL flushed (`fsync`) before the commit returns; replication |

**Isolation is the letter with knobs.** Full isolation (serializable) costs throughput, so SQL defines weaker levels by which anomalies they allow:

| Anomaly | What happens | Read Uncommitted | Read Committed | Repeatable Read / Snapshot | Serializable |
|---|---|---|---|---|---|
| Dirty read | See another tx's uncommitted write | possible | – | – | – |
| Non-repeatable read | Same row read twice, different values | possible | possible | – | – |
| Lost update | Two read-modify-writes; one overwrites the other | possible | possible | prevented in PostgreSQL, **not in MySQL** | – |
| Phantom | Same range query, new rows appear | possible | possible | prevented by snapshots for reads | – |
| Write skew | Two tx read overlapping data, write different rows, together break an invariant | possible | possible | **possible** | – |

Defaults: **PostgreSQL, Oracle, SQL Server: Read Committed. MySQL InnoDB: Repeatable Read.**

### MVCC

Most engines use **multi-version concurrency control**: a write creates a new row version; each transaction reads the versions visible to its snapshot. Readers never block writers and writers never block readers. Writers still block writers on the same row (row locks). Old versions are cleaned up later (PostgreSQL `VACUUM`, InnoDB purge); a long-running transaction holds them all back.

- **Read Committed:** a new snapshot per statement.
- **Repeatable Read / Snapshot Isolation:** one snapshot for the whole transaction. PostgreSQL also aborts a transaction that tries to update a row changed since its snapshot (first committer wins). **MySQL doesn't**: its updates read the latest version ("current read") and silently overwrite.
- **Serializable:** PostgreSQL uses SSI (snapshot isolation plus tracking read/write dependencies; it aborts one transaction of a dangerous cycle). MySQL turns plain `SELECT`s into locking reads. CockroachDB and Spanner are serializable by default.

## 2. Why It Matters for an Architect

- **Most concurrency bugs in business code are lost updates and write skew,** and they pass every single-user test. Read Committed (the common default) prevents neither.
- **Choosing the level is choosing a failure mode:** weaker levels give silent anomalies; stronger levels give serialization failures that the application **must retry**.
- **Transaction scope is a design decision:** keep transactions short, never hold one open across a network call or user think time, and know where the boundary is in Spring (`@Transactional` on public methods called through the proxy).
- **Distributed transactions** across services or databases are a different problem (2PC, sagas, outbox): see [module 06](../../06-messaging-and-streaming) and [module 07](../../07-distributed-systems).

## 3. Scenario: Anomalies by Isolation Level

[`MvccStore`](src/main/java/com/sysdesign/tx/MvccStore.java) is a small MVCC engine: versions stamped with commit timestamps, per-transaction write buffers, and commit-time checks per level. [`Anomalies`](src/main/java/com/sysdesign/tx/Anomalies.java) runs fixed interleavings:

| Scenario | Read Committed | Snapshot | Serializable |
|---|---|---|---|
| **Non-repeatable read:** T1 reads 100, T2 commits 50, T1 reads again | `100` then `50` | `100` then `100` | `100` then `100` |
| **Lost update:** two +10 deposits on 100 | `110`: one deposit lost | T2 aborted, retry → 120 | T2 aborted, retry → 120 |
| **Write skew:** Alice and Bob each see 2 doctors on call and go off call | 0 on call | **0 on call** | Bob aborted, 1 on call |

Write skew is the anomaly people miss: the two transactions write **different rows**, so there is no write-write conflict for snapshot isolation to detect. Only serializable (or an explicit lock or constraint) catches it. Real-world shapes: double-booking a meeting room, two withdrawals checking the same total, usernames claimed twice, overlapping shifts.

## 4. Scenario: Lost Update with Real JDBC

[`Bank`](src/main/java/com/sysdesign/tx/Bank.java) uses H2 (Read Committed) with two connections:

- **Read-modify-write, interleaved:** both read 100, both write 110. Final balance **110**, no error anywhere.
- **Version column (optimistic):** T2's `UPDATE ... WHERE version = ?` matches 0 rows, so it re-reads and retries. Final balance **120** after one retry.

[`TransactionsDemo`](src/main/java/com/sysdesign/tx/TransactionsDemo.java) then runs 8 threads × 200 deposits with each approach. The naive one loses deposits (how many depends on timing); the three fixes always reach 1,600:

| Fix | SQL | Best for |
|---|---|---|
| **Atomic update** | `UPDATE account SET balance = balance + ? WHERE id = ?` | Arithmetic the database can do; add `AND balance >= ?` for a guard |
| **Optimistic lock** | `UPDATE ... SET version = version + 1 WHERE id = ? AND version = ?` | Low contention, long user flows (JPA `@Version`, HTTP `If-Match` ETags) |
| **Pessimistic lock** | `SELECT ... FOR UPDATE`, then update | High contention, short transactions; watch lock order (deadlocks) and timeouts |

Fixes for write skew: serializable isolation with retries; lock the rows the decision depends on (`SELECT ... FOR UPDATE` on both doctors); **materialize the conflict** (a row per room-slot, so concurrent bookings collide on one row); or a constraint (`UNIQUE`, PostgreSQL `EXCLUDE USING gist` for overlapping ranges).

## 5. Spring `@Transactional` Essentials

```java
@Transactional(isolation = Isolation.SERIALIZABLE, timeout = 5)
@Retryable(retryFor = {CannotAcquireLockException.class, ConcurrencyFailureException.class}, maxAttempts = 3)
public void bookRoom(long roomId, Slot slot) { ... }
```

- **Propagation:** `REQUIRED` (join or start), `REQUIRES_NEW` (suspend and start a separate one, e.g. audit logging that must survive a rollback), `NESTED` (savepoint).
- **Rollback rules:** by default only unchecked exceptions roll back. Use `rollbackFor` for checked ones.
- **Proxy pitfall:** calling a `@Transactional` method from the same class bypasses the proxy; no transaction starts.
- **`readOnly = true`:** lets Hibernate skip dirty checking and lets routing send the query to a replica ([Replication](../replication)).
- **Retries belong outside the transaction:** a retry must start a fresh transaction (Spring Retry / Resilience4j around the transactional bean).
- **Never** call remote services inside a transaction: the connection and locks are held for the whole call.

## 6. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Level | Read Committed: few aborts, anomalies handled in code | Serializable: correct by default, aborts + retries, lower throughput under contention |
| Locking | Optimistic: no waiting, retries on conflict | Pessimistic: waiting, deadlock risk, no wasted work |
| Transaction size | Big: simple code, long locks, bloat | Small: more commits, intermediate states visible |
| Correctness tool | Isolation level | Constraints and atomic SQL: cheaper, local, always on |

## 7. Anti-patterns

- **Read-modify-write in Java under Read Committed** without a version or lock.
- **Assuming MySQL Repeatable Read prevents lost updates.**
- **Serializable without retry logic:** users see random 500s.
- **Long transactions:** holding connections, blocking `VACUUM`, causing replication conflicts.
- **Remote calls or message sends inside a DB transaction** (use the outbox pattern instead).
- **Catching an exception inside `@Transactional` and continuing:** the transaction may already be marked rollback-only.
- **Inconsistent lock ordering** across code paths, causing deadlocks.

## 8. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Declarative transactions | Spring `@Transactional`, `TransactionTemplate` for programmatic control |
| Optimistic locking | JPA `@Version`; Spring Data JDBC `@Version`; `OptimisticLockingFailureException` |
| Pessimistic locking | `@Lock(LockModeType.PESSIMISTIC_WRITE)` in Spring Data JPA; `jakarta.persistence.lock.timeout` hint |
| Retries | Spring Retry `@Retryable`, Resilience4j `Retry` |
| Diagnostics | PostgreSQL `pg_locks`, `pg_stat_activity` (`idle in transaction`); MySQL `SHOW ENGINE INNODB STATUS` |
| Tests | Testcontainers with the real database: isolation behavior differs between engines and H2 |

## 9. Design Checklist

- [ ] Every read-modify-write path uses an atomic update, a version, or a lock
- [ ] Invariants that span rows identified and protected (serializable, lock, or constraint)
- [ ] Isolation level chosen deliberately, per database's actual semantics
- [ ] Serialization failures and deadlocks retried outside the transaction, with a limit
- [ ] Transactions short, with timeouts; no remote calls inside
- [ ] Long-running transaction alerts (`idle in transaction`, oldest xmin age)

## 10. Code Examples

| Class | Scenario |
|---|---|
| [`MvccStore`](src/main/java/com/sysdesign/tx/MvccStore.java) | Versioned rows, snapshots, first-committer-wins, read-set validation |
| [`Anomalies`](src/main/java/com/sysdesign/tx/Anomalies.java) | Non-repeatable read, lost update, write skew at each level |
| [`Bank`](src/main/java/com/sysdesign/tx/Bank.java) | JDBC on H2: naive, atomic, optimistic, pessimistic deposits; interleaved lost update |
| [`TransactionsDemo`](src/main/java/com/sysdesign/tx/TransactionsDemo.java) | Runs the anomaly table, the interleavings and the concurrent comparison |

### Run it

From `05-databases/` (needs H2 in the local Maven repository or network access):

```bash
mvn test -pl transactions-and-isolation
mvn dependency:copy-dependencies -DincludeScope=runtime -pl transactions-and-isolation
java -cp "transactions-and-isolation/target/classes:transactions-and-isolation/target/dependency/*" com.sysdesign.tx.TransactionsDemo
```

On Windows use `;` instead of `:` in the classpath.

---

## 11. Interview Questions

1. **Explain ACID.**
   Atomicity (all or nothing, via undo/WAL), Consistency (invariants hold), Isolation (concurrent transactions behave as if separated, to a configurable degree), Durability (committed data survives crashes, via WAL fsync).

2. **What are the isolation levels and their anomalies?**
   Read Uncommitted (dirty reads), Read Committed (non-repeatable reads, lost updates), Repeatable Read/Snapshot (write skew; phantoms in lock-based engines), Serializable (none).

3. **What is MVCC?**
   Writers create new row versions; readers see a consistent snapshot of versions committed before their snapshot. Readers and writers don't block each other; old versions are garbage-collected.

4. **What is a lost update and how do you prevent it?**
   Two transactions read a value, modify it and write it back; one write is lost. Prevent with atomic SQL updates, optimistic version checks, `SELECT FOR UPDATE`, or an isolation level that detects it (PostgreSQL Repeatable Read).

5. **What is write skew?**
   Two transactions read the same data, make decisions, and write different rows, together violating an invariant. Snapshot isolation allows it; serializable, explicit locks or materialized conflicts prevent it.

6. **Optimistic vs pessimistic locking?**
   Optimistic detects conflicts at write time and retries: best with low contention. Pessimistic locks up front and makes others wait: best with high contention and short transactions.

7. **Why does Spring's `@Transactional` sometimes not work?**
   Self-invocation bypasses the proxy; non-public methods; checked exceptions don't roll back by default; the exception was caught inside.

8. **Does MySQL's Repeatable Read equal PostgreSQL's?**
   No. Both give a stable snapshot for plain reads, but MySQL's updates and locking reads see the latest data and overwrite without error, so lost updates still happen; PostgreSQL aborts with a serialization error.

9. **How does PostgreSQL implement Serializable?**
   Serializable Snapshot Isolation: snapshot isolation plus tracking of read-write dependencies; if a dangerous structure (two consecutive rw-antidependencies in a cycle) appears, one transaction aborts.

---

## 12. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 7 (Transactions)
- Berenson et al., *A Critique of ANSI SQL Isolation Levels* (SIGMOD 1995)
- Ports, Grittner, *Serializable Snapshot Isolation in PostgreSQL* (VLDB 2012)
- PostgreSQL docs, *Transaction Isolation* and *Explicit Locking*
- MySQL docs, *Transaction Isolation Levels* and *Consistent Nonlocking Reads*
- Spring Framework docs, *Transaction Management*
- Jepsen, *Consistency Models* (jepsen.io/consistency)
