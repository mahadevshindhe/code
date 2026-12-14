# Level 4 – Transactions and Concurrency

Topics 35–48. Goal: reason precisely about what concurrent transactions see and block. This is where most production data bugs live.

---

## 35. ACID properties

| Property | Guarantee | How InnoDB implements it |
|---|---|---|
| **Atomicity** | All or nothing | Undo log rolls back partial work |
| **Consistency** | Constraints hold before and after | PK/FK/UNIQUE/CHECK + your invariants in transactions |
| **Isolation** | Concurrent transactions don't see each other's in-flight changes (to a degree) | MVCC + locks, tuned by the isolation level |
| **Durability** | Committed data survives a crash | Redo log + `innodb_flush_log_at_trx_commit=1`, doublewrite, `sync_binlog=1` |

**Architect's view.** ACID holds **within one MySQL instance**. Across services, or between a DB and a message broker, you have no ACID: you need the outbox and saga patterns (topics 104–105). And durability across machines depends on replication mode (topic 66).

---

## 36. Transaction lifecycle

```
 BEGIN / START TRANSACTION (or first statement when autocommit=0)
   │  trx id assigned lazily at the first write; read-only trx get no id (cheap)
   │  consistent snapshot (read view) created at the first consistent read (RR)
   ▼
 ACTIVE ── statements: acquire row locks, write undo + redo
   │
   ├── COMMIT ──► prepare (redo) → binlog write/fsync → commit (redo mark) → release locks
   │
   └── ROLLBACK ─► apply undo, release locks
```

- **autocommit=1** (the default): each statement is its own transaction.
- `START TRANSACTION READ ONLY` lets InnoDB skip assigning a trx id, which is a useful optimization for reporting reads. Spring sets it with `@Transactional(readOnly = true)` (Connector/J sends `SET SESSION TRANSACTION READ ONLY`).
- `START TRANSACTION WITH CONSISTENT SNAPSHOT` creates the read view immediately.
- **Implicit commit**: DDL, `LOCK TABLES`, `CREATE USER` and similar.
- A client disconnect, or `innodb_lock_wait_timeout` with `innodb_rollback_on_timeout=ON`, rolls back. By default a lock-wait timeout rolls back **only the statement**, not the transaction.

**Keep transactions short.** Locks are held until commit, and the read view pins undo.

---

## 37. COMMIT and ROLLBACK

```sql
START TRANSACTION;
UPDATE account SET balance = balance - 100 WHERE id = 1 AND balance >= 100;
-- app checks affected rows = 1, otherwise ROLLBACK
UPDATE account SET balance = balance + 100 WHERE id = 2;
INSERT INTO ledger (from_id, to_id, amount) VALUES (1, 2, 100);
COMMIT;

-- Savepoints for partial rollback
START TRANSACTION;
INSERT INTO orders (customer_id) VALUES (1);
SAVEPOINT sp1;
INSERT INTO order_item VALUES (LAST_INSERT_ID(), 999, 1, 10.00);   -- FK error
ROLLBACK TO SAVEPOINT sp1;
COMMIT;
```

JDBC equivalent:
```java
try (Connection c = ds.getConnection()) {
    c.setAutoCommit(false);
    try {
        // ... statements
        c.commit();
    } catch (SQLException e) {
        c.rollback();
        throw e;
    }
}
```

**Pitfalls.**
- An error in MySQL **does not abort the transaction**, unlike PostgreSQL. The failing statement is rolled back, earlier statements remain, and your code must decide whether to roll back.
- Uncommitted transactions on pooled connections. HikariCP rolls back on return if autocommit is false, but do not rely on it.
- In Spring, rollback happens only for unchecked exceptions by default (topic 96).

---

## 38. Isolation levels

The SQL standard defines levels by which anomalies they allow:

| Level | Dirty read | Non-repeatable read | Phantom | MySQL notes |
|---|---|---|---|---|
| READ UNCOMMITTED | Possible | Possible | Possible | Almost never used |
| READ COMMITTED | — | Possible | Possible | New snapshot per statement; no gap locks |
| **REPEATABLE READ** (MySQL default) | — | — | Prevented for consistent reads; locking reads use next-key locks | Snapshot per transaction |
| SERIALIZABLE | — | — | — | Plain `SELECT` becomes `SELECT ... FOR SHARE` |

```sql
SELECT @@transaction_isolation;
SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED;
SET TRANSACTION ISOLATION LEVEL SERIALIZABLE;      -- next transaction only
SET PERSIST transaction_isolation = 'READ-COMMITTED';
```

**Two kinds of read in InnoDB** (the key to everything in this level):
- **Consistent (snapshot) read**: plain `SELECT`. Reads from MVCC (topic 44) and takes no locks.
- **Locking (current) read**: `SELECT ... FOR UPDATE / FOR SHARE`, `UPDATE`, `DELETE`. Reads the **latest committed** version and locks it.

So even at REPEATABLE READ, an `UPDATE` can see rows that your snapshot `SELECT` does not. That is the classic surprise.

---

## 39. Read Uncommitted

A transaction may read other transactions' **uncommitted** changes (dirty reads).

```
T1: UPDATE account SET balance = 0 WHERE id=1;    (not committed)
T2 (RU): SELECT balance FROM account WHERE id=1;  → 0   ← dirty
T1: ROLLBACK;                                      T2 acted on data that never existed
```

Use: approximate monitoring queries on very busy tables, where you need no locks and no snapshot overhead. In practice READ COMMITTED snapshot reads are just as non-blocking, so **don't use RU**.

---

## 40. Read Committed

Each **statement** sees a fresh snapshot of committed data.

```
T1 (RC): SELECT balance FROM account WHERE id=1;  → 100
T2:      UPDATE account SET balance=50 WHERE id=1; COMMIT;
T1 (RC): SELECT balance FROM account WHERE id=1;  → 50   ← non-repeatable read
```

InnoDB specifics under RC:
- **No gap locks** for searches and index scans (only for FK and duplicate-key checks), so fewer deadlocks and higher insert concurrency.
- **Semi-consistent read**: an `UPDATE` releases locks on rows that do not match the `WHERE`.
- Requires `binlog_format=ROW`.

**Architect's view.** Many high-throughput OLTP systems (and the PostgreSQL and Oracle defaults) run at RC. It works well when combined with **optimistic locking** (`@Version`) or conditional updates. Choose RC when gap-lock deadlocks hurt you; stay on RR when you rely on stable snapshots within a transaction.

---

## 41. Repeatable Read

The **MySQL default**. The first consistent read creates a snapshot, and every later plain `SELECT` in the transaction sees the same data.

```
T1 (RR): START TRANSACTION; SELECT balance … id=1 → 100
T2:      UPDATE … SET balance=50 WHERE id=1; COMMIT;
T1 (RR): SELECT balance … id=1 → 100      (same snapshot)
T1 (RR): SELECT balance … id=1 FOR UPDATE → 50   (locking read sees latest!)
T1 (RR): UPDATE account SET balance = balance - 10 WHERE id=1;   → 40, based on latest
```

- Locking reads, `UPDATE` and `DELETE` use **next-key locks** (topic 48), which block inserts into scanned ranges and so prevent phantoms for locking reads.
- **Lost update is still possible** if you read with a plain `SELECT` and then write a value computed in Java:
  ```
  T1: SELECT stock → 10       T2: SELECT stock → 10
  T1: UPDATE SET stock=9      T2: UPDATE SET stock=9   (one decrement lost)
  ```
  Fix it with `SET stock = stock - 1`, `SELECT ... FOR UPDATE`, or `@Version`.

---

## 42. Serializable

Like RR, but with autocommit off every plain `SELECT` is implicitly `SELECT ... FOR SHARE`. Readers take shared next-key locks and so block writers, which makes the result equivalent to some serial order.

**Cost**: much more locking, lock waits and deadlocks; throughput drops. **Use**: rare, for short critical sections where you cannot express the invariant with a constraint or an explicit lock. Prefer targeted `FOR UPDATE` at RR or RC.

---

## 43. Dirty reads, non-repeatable reads and phantom reads

| Anomaly | Definition | Prevented at (MySQL) |
|---|---|---|
| **Dirty read** | Read another transaction's uncommitted data | RC and above |
| **Non-repeatable read** | The same row read twice gives different values | RR and above (snapshot reads) |
| **Phantom read** | The same range query returns new rows | RR snapshot reads; locking reads via next-key locks; SERIALIZABLE fully |
| **Lost update** | Two read-modify-write cycles overwrite each other | Not by any level with plain SELECT; use atomic updates or locks |
| **Write skew** | Two transactions read overlapping data, each writes a disjoint row, and the invariant breaks | SERIALIZABLE, or `FOR UPDATE` on the rows you read |

Write-skew example: "at least one doctor on call". T1 and T2 each see two on call, each sets themselves off call, and the result is zero on call. Fix: `SELECT ... FROM oncall WHERE shift=? FOR UPDATE` before deciding.

Phantom demo at RR:
```sql
-- T1
START TRANSACTION;
SELECT COUNT(*) FROM orders WHERE customer_id = 7;              -- 3 (snapshot)
-- T2: INSERT INTO orders (customer_id) VALUES (7); COMMIT;
SELECT COUNT(*) FROM orders WHERE customer_id = 7;              -- 3 (no phantom)
SELECT COUNT(*) FROM orders WHERE customer_id = 7 FOR SHARE;    -- 4 (current read)
UPDATE orders SET status='PAID' WHERE customer_id = 7;          -- touches 4 rows!
```

---

## 44. MVCC (Multi-Version Concurrency Control)

**Concept.** Readers don't block writers, and writers don't block readers. Each row has hidden columns:
- `DB_TRX_ID`: the last transaction that modified it
- `DB_ROLL_PTR`: a pointer to the undo record holding the previous version

```
 clustered row (latest) ──roll_ptr──► undo v2 ──roll_ptr──► undo v1
   trx=105, stock=8                    trx=98, stock=9       trx=80, stock=10
```

A **read view** records: the transactions active when it was created (`m_ids`), the lowest active id, and the next id to be assigned. For each row version: if it is visible (committed before the view was created), return it; otherwise follow `roll_ptr` to an older version.

- At **RR** the read view is created once per transaction; at **RC**, once per statement.
- **Secondary indexes** are not versioned the same way. InnoDB may have to check the clustered record, so covering-index reads lose some benefit under heavy updates.
- **Purge** deletes undo records once no read view can need them. A long transaction means long version chains, slow reads and undo growth (topic 27).

**Architect's view.** MVCC is why reporting `SELECT`s don't block OLTP writes in MySQL. It is also why one forgotten open transaction (an idle `@Transactional`, a stuck batch, an open IDE session) can slowly degrade the whole server. Alert on transaction age.

---

## 45. Optimistic and pessimistic locking

| | Optimistic | Pessimistic |
|---|---|---|
| Idea | Assume no conflict; detect it at write | Lock before reading so nobody else can change the data |
| Mechanism | `version` column checked in `UPDATE ... WHERE version = ?` | `SELECT ... FOR UPDATE` / `FOR SHARE` |
| Blocking | None; the loser retries | Others wait (or fail fast with `NOWAIT`) |
| Best for | Low contention, long think-time (user edits a form) | High contention on hot rows, short critical sections |
| Failure mode | Retry storms under high contention | Deadlocks, lock waits, pool exhaustion |

Optimistic in SQL:
```sql
SELECT id, stock, version FROM product WHERE id = 10;               -- version = 5
UPDATE product SET stock = 7, version = version + 1
WHERE id = 10 AND version = 5;                                       -- 0 rows → conflict → retry
```

Pessimistic in SQL:
```sql
START TRANSACTION;
SELECT stock FROM product WHERE id = 10 FOR UPDATE;          -- X lock on the row
UPDATE product SET stock = stock - 3 WHERE id = 10;
COMMIT;

SELECT * FROM job_queue WHERE status='READY' ORDER BY id LIMIT 10
FOR UPDATE SKIP LOCKED;     -- work queue: each worker takes different rows
SELECT * FROM product WHERE id = 10 FOR UPDATE NOWAIT;  -- fail immediately if locked
```

Java and Spring mapping: `@Version` (topic 100), `@Lock(PESSIMISTIC_WRITE)` (topic 101).

---

## 46. Row-level and table-level locks

**InnoDB row-lock modes**

| | S (shared) | X (exclusive) |
|---|---|---|
| **S** | Compatible | Conflict |
| **X** | Conflict | Conflict |

**Intention locks** (IS, IX) are taken at table level before row locks, so a table-level lock request can detect row locks quickly.

**Important:** InnoDB locks **index records**, not rows. If no index serves the `WHERE` of an `UPDATE` or locking read, InnoDB scans the clustered index and **locks every row it scans**, which behaves like a table lock.

```sql
UPDATE orders SET status='PAID' WHERE note = 'x';   -- `note` not indexed → locks the whole table's rows
```

Table-level locks:
- `LOCK TABLES t WRITE` (avoid with InnoDB; it causes an implicit commit)
- **Metadata locks (MDL)**: any open transaction that touched a table holds a shared MDL. An `ALTER TABLE` waits for an exclusive MDL, **and every new query queues behind the ALTER**, which can take an outage.
- `FLUSH TABLES WITH READ LOCK` (used by some backup tools)
- AUTO-INC locks (mode 2 "interleaved" is the 8.0 default; no table lock)

```sql
-- who blocks whom
SELECT * FROM sys.innodb_lock_waits\G
SELECT * FROM performance_schema.data_locks;
SELECT * FROM performance_schema.metadata_locks WHERE object_schema='shop';
SELECT * FROM sys.schema_table_lock_waits;
```

**Pitfall.** Always set `lock_wait_timeout` low (for example 5 seconds) in migration sessions, so a blocked `ALTER` fails instead of freezing traffic.

---

## 47. Deadlocks and lock contention

**Deadlock.** T1 holds A and waits for B; T2 holds B and waits for A. InnoDB detects the cycle immediately (`innodb_deadlock_detect=ON`), rolls back the transaction that is cheapest to undo, and returns **error 1213 (SQLState 40001)**.

```
T1: UPDATE account SET … WHERE id = 1;   -- X(1)
T2: UPDATE account SET … WHERE id = 2;   -- X(2)
T1: UPDATE account SET … WHERE id = 2;   -- waits for T2
T2: UPDATE account SET … WHERE id = 1;   -- deadlock → one is rolled back
```

**Prevention checklist:**
1. Access rows in a **consistent order** (for example, sort ids before updating: `min(id1,id2)` first).
2. Keep transactions **short**; no remote calls inside them.
3. **Index** the columns in the `WHERE` of updates and locking reads, so fewer rows are locked.
4. Prefer **READ COMMITTED** if gap-lock deadlocks dominate.
5. Use `SKIP LOCKED` for queues.
6. **Retry** on 1213 and 1205 (lock wait timeout) with backoff. Deadlocks are normal at scale, so the app must handle them (Spring: `@Retryable` on `CannotAcquireLockException` / `DeadlockLoserDataAccessException`).

**Diagnose:**
```sql
SHOW ENGINE INNODB STATUS\G                -- LATEST DETECTED DEADLOCK section
SET PERSIST innodb_print_all_deadlocks = ON;  -- log every deadlock to the error log
SELECT * FROM performance_schema.events_errors_summary_global_by_error WHERE error_number IN (1205,1213);
```

**Hot-row contention** (a single counter or inventory row): it is not a deadlock but a serialization point. Fixes: shard the counter into N rows and sum them, queue-and-batch updates, or move the counter to Redis and reconcile.

---

## 48. Gap locks and next-key locks

InnoDB lock types on an index:

| Lock | Locks | Purpose |
|---|---|---|
| **Record lock** | One index record | Protect a row |
| **Gap lock** | The gap *between* records (not the records) | Stop inserts into a range (phantoms) |
| **Next-key lock** | Record + the gap before it | Default for RR locking reads and scans |
| **Insert intention lock** | A special gap lock taken by INSERT | Concurrent inserts into the same gap at different positions don't conflict with each other, but do conflict with gap locks |

Example index values on `orders.customer_id`: `10, 20, 30`.

```
 (-∞,10]  (10,20]  (20,30]  (30,+∞)     ← next-key intervals
```

```sql
-- RR:
SELECT * FROM orders WHERE customer_id BETWEEN 15 AND 25 FOR UPDATE;
-- locks next-key (10,20], (20,30]  → INSERT customer_id=12, 22, 28 all BLOCKED

SELECT * FROM orders WHERE id = 20 FOR UPDATE;          -- unique index, exact match
-- record lock only (no gap)

SELECT * FROM orders WHERE id = 25 FOR UPDATE;          -- unique index, row does NOT exist
-- gap lock (20,30) → blocks inserts of 21..29
```

**Classic gap-lock deadlock** ("check-then-insert"):
```
T1: SELECT … WHERE id=25 FOR UPDATE  (gap lock 20–30, row absent)
T2: SELECT … WHERE id=26 FOR UPDATE  (gap locks are compatible with each other!)
T1: INSERT id=25 → waits on T2's gap
T2: INSERT id=26 → waits on T1's gap → DEADLOCK
```
Fix: use `INSERT ... ON DUPLICATE KEY UPDATE` or catch duplicate-key errors instead of check-then-insert, or use READ COMMITTED.

**Rule of thumb.** Gap locks exist only at RR and SERIALIZABLE, and only for locking reads and writes. Under RC they are used only for FK and duplicate checks.
