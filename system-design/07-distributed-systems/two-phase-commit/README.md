# Two-Phase Commit

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Two-phase commit (2PC) makes a transaction across several databases or shards **atomic**: all commit or all abort. A **coordinator** runs the protocol; the databases are **participants** (or resource managers).

```
            Phase 1: prepare (vote)              Phase 2: commit (decision)
Coordinator ──PREPARE──► P1, P2          ──COMMIT──► P1, P2
            ◄──YES────── P1, P2          ◄──ACK───── P1, P2
                          │                  ▲
                 writes redo/undo +          │
                 "prepared" to disk,   decision forced to the coordinator's
                 keeps its locks       log BEFORE sending: the commit point
```

1. **Prepare:** each participant does everything needed to commit, writes it durably and votes. **YES is a promise:** it can commit later even after a crash, and it gives up the right to abort on its own.
2. **Decide:** all YES → the coordinator logs COMMIT. Any NO, or a timeout → it logs ABORT.
3. **Complete:** participants apply the decision, release locks and acknowledge. The coordinator retries until everyone has acknowledged.

| Term | Meaning |
|---|---|
| **Commit point** | The moment the decision is durable in the coordinator's log. From here it must finish |
| **In doubt** | A participant that voted YES and does not yet know the decision. It must hold its locks and wait |
| **Presumed abort** | Optimization: no record in the coordinator's log means "aborted", which saves log writes |
| **Read-only vote** | A participant with no changes can drop out after phase 1 |
| **Heuristic decision** | An operator or timeout forces an in-doubt participant. Can break atomicity |

### What 2PC does not give you

- **Not consensus.** It needs *every* participant, whereas [Raft](../consensus-raft) needs a majority.
- **Not isolation.** It settles whether everyone commits. Participants commit at slightly different moments, so a reader querying both can see one committed and the other not. Global isolation needs additional mechanisms (distributed locking, or global timestamps as in Spanner).
- **Nothing to do with two-phase *locking* (2PL),** which is concurrency control within a database.

## 2. Why It Matters for an Architect

- **You inherit its availability.** Every participant and the coordinator must be up. Three components at 99.9% give 0.999³ ≈ 99.7%, about 26 hours of downtime a year instead of 9.
- **Locks are held across network round trips.** Throughput on contended rows drops sharply, and a coordinator failure holds them until recovery.
- **Support is uneven.** Relational databases and JMS brokers usually support XA. Kafka, most NoSQL databases, RabbitMQ and HTTP APIs do not.
- **It is alive inside databases.** Spanner, CockroachDB, YugabyteDB, Citus and Vitess use 2PC between shards. There it works well because one vendor controls every participant and, in the consensus-based ones, replicates them so failures rarely block.
- **Rule of thumb:** inside a distributed database, fine. Between services owned by different teams, use a [saga](../saga-pattern).

## 3. Scenario: A Successful Transfer

Move 100 from an account in database A to one in database B.

| Step | Coordinator | DB A | DB B |
|---|---|---|---|
| 1 | Starts global tx `X1` | `balance -= 100` (row locked) | `balance += 100` (row locked) |
| 2 | Sends PREPARE | Writes "prepared X1", votes YES | Writes "prepared X1", votes YES |
| 3 | Logs COMMIT X1 | In doubt | In doubt |
| 4 | Sends COMMIT | Commits, unlocks, acks | Commits, unlocks, acks |
| 5 | Forgets X1 | | |

**Cost:** two round trips and about 4N messages for N participants. Each participant forces two log writes (prepared, committed) and the coordinator forces one.

## 4. Scenario: Failures at Each Point

| Failure | Result |
|---|---|
| Participant crashes **before voting** | Coordinator times out and aborts |
| Participant votes **NO** | Abort everywhere |
| Participant crashes **after voting YES** | On restart it finds "prepared" in its log, asks for the decision and applies it |
| Coordinator crashes **before logging a decision** | On recovery it aborts. Until then prepared participants wait |
| Coordinator crashes **after logging COMMIT**, before telling everyone | **Blocking:** in-doubt participants hold locks until it recovers, then commit |
| Decision message lost | Coordinator resends; participants treat duplicates as already done |

### Why an in-doubt participant cannot just decide

P1 voted YES and hears nothing more. If it aborts, P2 may already have been told to commit. If it commits, the coordinator may have aborted because P2 voted NO. It can ask P2, but if P2 is also in doubt or is unreachable, no safe choice exists. This is the **blocking problem**.

## 5. Scenario: Reducing the Blocking

| Approach | Idea | Verdict |
|---|---|---|
| **Three-phase commit (3PC)** | Adds a pre-commit phase so survivors can decide | Assumes bounded delays and no partitions; a partition can break atomicity. Rarely used |
| **Replicated coordinator and participants** | Put each behind Raft or Paxos, so a single crash is hidden by failover | What Spanner and CockroachDB do. Costs extra round trips |
| **Highly available transaction log** | Coordinator log on durable shared storage so a new instance can recover | The practical minimum for application-level XA |
| **Parallel commit** | Record the decision together with the prepares | CockroachDB optimization that saves a round trip |

## 6. XA and In-Doubt Transactions in Practice

**XA** is the X/Open standard interface between a transaction manager and resource managers. **JTA** (Jakarta Transactions) is its Java API. The calls are `xa_start`, `xa_end`, `xa_prepare`, `xa_commit`, `xa_rollback` and `xa_recover`.

PostgreSQL exposes the same protocol in SQL:

```sql
BEGIN;
UPDATE account SET balance = balance - 100 WHERE id = 1;
PREPARE TRANSACTION 'X1';        -- phase 1: survives a crash, keeps locks

COMMIT PREPARED 'X1';            -- phase 2, possibly from another session
-- or: ROLLBACK PREPARED 'X1';

SELECT gid, prepared, owner, database FROM pg_prepared_xacts ORDER BY prepared;
```

- PostgreSQL disables this by default (`max_prepared_transactions = 0`).
- A **forgotten prepared transaction** holds locks and stops `VACUUM` from cleaning up, even across restarts. Alert on anything older than a few minutes.
- MySQL: `XA RECOVER` lists them.
- **Find the coordinator's decision before resolving one by hand.** A wrong guess makes the databases disagree permanently.

## 7. Alternatives

| Situation | Better option |
|---|---|
| Update a database **and** publish a message | [Transactional outbox](../../06-messaging-and-streaming/transactional-outbox): one local transaction |
| A business process across services | [Saga](../saga-pattern), or TCC if you need reservations |
| Two schemas in the same database server | One local transaction with one connection |
| Data that always changes together | Put it in one database, or in the same shard |
| Horizontal scale **and** multi-row ACID | A distributed SQL database that runs 2PC for you |
| Consume from Kafka and write to a database | Idempotent consumer ([Delivery Semantics](../../06-messaging-and-streaming/delivery-semantics)) |

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Consistency across resources | 2PC: atomic, blocking, slow under contention | Saga: available, intermediate states visible |
| Who runs it | Application-level XA: works across vendors, you operate recovery | Distributed database: built in, one vendor |
| Prepare timeout | Short: frees locks sooner, more aborts | Long: fewer aborts, longer lock times |
| In-doubt handling | Wait for the coordinator: correct, blocked | Heuristic decision: unblocks, may corrupt |

## 9. Anti-patterns

- **2PC across microservices over HTTP.** It couples availability and lets one team's outage lock another team's rows.
- **A coordinator with its log on ephemeral container storage.** Losing the log leaves participants in doubt with nobody able to answer.
- **User interaction or remote calls inside a global transaction.**
- **Mixing XA and non-XA resources and assuming atomicity.** "Last resource" tricks allow one non-XA participant but leave a failure window.
- **Nesting commits of two transaction managers** ("best effort 1PC", the deprecated `ChainedTransactionManager`) and calling it atomic. The second commit can fail after the first succeeded.
- **Automatic heuristic rollback** to clear alerts.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| JTA transaction manager | Narayana, Atomikos (both provide Spring Boot integration), or the application server's own |
| Spring integration | `JtaTransactionManager`; `@Transactional` then spans all enlisted XA resources |
| XA data sources | `PGXADataSource`, `MysqlXADataSource`, Oracle `OracleXADataSource` |
| 2PC-style across services | Apache Seata (AT, TCC, Saga and XA modes) |
| Prefer instead | Outbox, saga, distributed SQL |

```java
// Requires a JTA transaction manager and both DataSources registered as XA resources.
// With ordinary DataSources this compiles and runs, but is NOT atomic.
@Service
public class TransferService {
    private final JdbcTemplate ledgerA;
    private final JdbcTemplate ledgerB;

    public TransferService(@Qualifier("ledgerA") JdbcTemplate ledgerA,
                           @Qualifier("ledgerB") JdbcTemplate ledgerB) {
        this.ledgerA = ledgerA;
        this.ledgerB = ledgerB;
    }

    @Transactional(timeout = 5)     // locks are held in both databases: keep it short
    public void transfer(long from, long to, BigDecimal amount) {
        int debited = ledgerA.update(
                "UPDATE account SET balance = balance - ? WHERE id = ? AND balance >= ?", amount, from, amount);
        if (debited == 0) {
            throw new InsufficientFundsException(from);
        }
        int credited = ledgerB.update("UPDATE account SET balance = balance + ? WHERE id = ?", amount, to);
        if (credited == 0) {
            throw new UnknownAccountException(to);
        }
    }   // prepare + commit on both databases happen here
}
```

## 11. Design Checklist

- [ ] Outbox, saga or co-locating the data considered and rejected for a stated reason
- [ ] Every resource really supports XA, and that support is tested
- [ ] Coordinator log on durable, backed-up storage, with a stable node identity
- [ ] Combined availability calculated and accepted
- [ ] Transactions short; no remote calls or user input inside
- [ ] Alert on old prepared transactions
- [ ] Runbook for resolving in-doubt transactions
- [ ] Coordinator crash between the two phases tested

---

## 12. Interview Questions

1. **Explain two-phase commit.**
   The coordinator asks all participants to prepare; each makes its work durable and votes. If all vote YES it logs COMMIT and tells everyone, otherwise ABORT.

2. **Why is 2PC called a blocking protocol?**
   A participant that voted YES may not decide alone. If the coordinator fails at that point, it waits with its locks held.

3. **What is the commit point?**
   When the coordinator's COMMIT record is durable. Before it, the transaction can abort; after it, it must commit everywhere.

4. **Does 3PC solve the problem?**
   Only with bounded delays and no partitions. Real systems replicate the coordinator and participants with consensus instead.

5. **2PC vs consensus?**
   2PC needs unanimity about one transaction across *different* data. Consensus needs a majority to agree on the *same* data. Spanner runs 2PC across Paxos groups, using both.

6. **Why don't microservices use 2PC?**
   It couples availability, holds locks across services, and many stores and APIs do not support it.

7. **How do you update a database and send a Kafka message atomically?**
   Not with XA: Kafka does not support it. Write the message to an outbox table in the same local transaction and relay it.

8. **You find a six-hour-old prepared transaction. What do you do?**
   Check the coordinator's log for the decision, then commit or roll back accordingly. If there is no record and the coordinator uses presumed abort, roll back. Then find out why recovery did not run.

9. **2PC vs 2PL?**
   2PC is atomic commit across nodes. 2PL is a locking discipline that provides serializable isolation.

---

## 13. References

- Jim Gray, *Notes on Data Base Operating Systems* (1978)
- Mohan, Lindsay, Obermarck, *Transaction Management in the R\* Distributed Database Management System* (1986): presumed abort
- Gray, Lamport, *Consensus on Transaction Commit* (2006)
- Corbett et al., *Spanner: Google's Globally-Distributed Database* (OSDI 2012)
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 9 (Distributed Transactions and Consensus)
- Pat Helland, *Life Beyond Distributed Transactions* (2007)
- PostgreSQL documentation, *PREPARE TRANSACTION*
- X/Open, *Distributed Transaction Processing: The XA Specification* (1991)
