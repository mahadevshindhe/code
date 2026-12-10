# 6. JTA Architecture: Transactions, XA and Two-Phase Commit

[← Performance](05-jpa-performance-and-pitfalls.md) · [Index](README.md) · [Next: Declarative Transactions →](07-declarative-transactions.md)

## 6.1 What JTA is

**Jakarta Transactions (JTA 2.0, `jakarta.transaction.*`)** is the standard Java API for demarcating transactions and coordinating **one or more transactional resources** (databases, JMS brokers, JCA connectors) so they commit or roll back as a unit.

It builds on the **X/Open DTP model** and the **XA protocol**.

```
            ┌──────────────────────┐
            │  Application (AP)    │ ── demarcates: begin / commit / rollback
            └──────────┬───────────┘
                       │ UserTransaction / @Transactional
                       ▼
            ┌──────────────────────┐
            │ Transaction Manager  │ ── coordinates, logs decisions, recovers
            │ (TM)                 │
            └───┬──────────────┬───┘
                │ XAResource   │ XAResource
                ▼              ▼
        ┌──────────────┐ ┌──────────────┐
        │ Resource     │ │ Resource     │  ── RMs: DB (XADataSource), JMS (XAConnectionFactory)
        │ Manager (RM) │ │ Manager (RM) │
        └──────────────┘ └──────────────┘
```

| Role | Java interface | Who uses it |
|------|----------------|-------------|
| Application demarcation | `jakarta.transaction.UserTransaction` | Application code (BMT) |
| Server / framework demarcation | `jakarta.transaction.TransactionManager` | Containers, frameworks (suspend/resume) |
| A single transaction | `jakarta.transaction.Transaction` | Enlisting resources, registering synchronizations |
| Resource adapter | `javax.transaction.xa.XAResource` (still in the JDK's `javax` namespace) | JDBC/JMS drivers |
| Callbacks | `jakarta.transaction.Synchronization` | `beforeCompletion` / `afterCompletion` (JPA flushes in `beforeCompletion`) |
| Integration registry | `jakarta.transaction.TransactionSynchronizationRegistry` | Frameworks: per-transaction resources, interposed synchronizations |
| Declarative | `@jakarta.transaction.Transactional`, `@TransactionScoped` | CDI beans |

### Implementations

| Transaction manager | Where |
|---------------------|-------|
| **Narayana** (formerly JBoss TS) | WildFly, JBoss EAP, Quarkus, Spring Boot (`narayana-spring-boot-starter`) |
| **Atomikos** | Standalone / Spring Boot (community starter, since Boot 3 is out of the core) |
| Open Liberty / WebSphere TM | IBM servers |
| Payara/GlassFish TM | Payara, GlassFish |
| Bitronix | Unmaintained. Don't use it for new projects. |

## 6.2 Programmatic usage

```java
@Resource UserTransaction utx;          // or JNDI: java:comp/UserTransaction
@PersistenceContext EntityManager em;
@Resource(lookup = "java:/jms/OrdersCF") ConnectionFactory cf;

public void placeOrder(Order o) throws Exception {
    utx.begin();
    try {
        em.persist(o);                                 // DB enlisted
        try (JMSContext ctx = cf.createContext()) {
            ctx.createProducer().send(queue, o.id());  // JMS enlisted
        }
        utx.commit();                                  // 2PC across DB + JMS
    } catch (Exception e) {
        if (utx.getStatus() != Status.STATUS_NO_TRANSACTION) utx.rollback();
        throw e;
    }
}
```

Useful API points:
- `setRollbackOnly()`: mark the transaction so it can only roll back (also via `EJBContext` / `TransactionSynchronizationRegistry`).
- `setTransactionTimeout(seconds)`: applies to transactions begun **afterward** on this thread.
- `getStatus()`: `STATUS_ACTIVE`, `STATUS_MARKED_ROLLBACK`, `STATUS_PREPARED`, `STATUS_COMMITTED`, `STATUS_ROLLEDBACK`, `STATUS_UNKNOWN`, `STATUS_NO_TRANSACTION`, `STATUS_PREPARING`, `STATUS_COMMITTING`, `STATUS_ROLLING_BACK`.
- Transactions are **bound to the thread**. JTA has no nested transactions. Calling `begin()` in an active transaction throws `NotSupportedException`.
- `TransactionManager.suspend()` / `resume(tx)` is how containers implement `REQUIRES_NEW` and `NOT_SUPPORTED`.

### Exceptions to know

| Exception | Meaning |
|-----------|---------|
| `RollbackException` | `commit()` was called but the transaction rolled back (marked rollback-only, timeout, or a resource voted no) |
| `HeuristicMixedException` | Some resources committed and others rolled back. **Data is inconsistent.** |
| `HeuristicRollbackException` | All resources rolled back heuristically |
| `SystemException` | Unexpected TM error |
| `IllegalStateException` | No transaction on this thread, or a wrong state |

## 6.3 Local vs global transactions

| | Local (resource) transaction | Global (XA / distributed) transaction |
|---|---|---|
| Resources | One (a JDBC connection) | Many |
| Coordinator | The resource itself | The transaction manager |
| API | `Connection.commit()`, `EntityTransaction`, Spring `JpaTransactionManager` | JTA |
| Protocol | 1-phase | **2PC** (with 1PC optimization when only one resource enlists) |
| Cost | Low | Extra round trips, TM log writes (fsync), held locks |

**Key insight:** you can **use the JTA API with a single resource**. The TM applies the **one-phase commit optimization**, so the overhead is small. The cost comes from **XA with multiple resources**.

## 6.4 Two-phase commit (2PC)

```
 TM                          RM1 (DB)                 RM2 (JMS)
  │── xa_start/xa_end ──────────►│                         │   (work done in transaction branches, each with an Xid)
  │                              │                         │
  │════ PHASE 1: PREPARE ═══════════════════════════════════════
  │── prepare(Xid1) ────────────►│ writes redo, holds locks
  │◄─────────────── XA_OK (vote yes)
  │── prepare(Xid2) ──────────────────────────────────────►│
  │◄──────────────────────────────────────── XA_OK
  │
  │  ► TM WRITES "COMMIT" DECISION TO ITS DURABLE LOG  ◄  (the commit point)
  │
  │════ PHASE 2: COMMIT ════════════════════════════════════════
  │── commit(Xid1) ─────────────►│ releases locks
  │── commit(Xid2) ───────────────────────────────────────►│
  │  ► TM forgets the transaction (log entry removed)
```

- If **any** RM votes no (or times out) in phase 1, the TM rolls back all branches.
- After a **yes vote** an RM is **in doubt**. It must keep locks and wait for the TM's decision, even across its own restart.
- The **TM log is the source of truth**. Losing it means in-doubt transactions cannot be resolved automatically.

### Optimizations

| Optimization | Effect |
|--------------|--------|
| One-phase commit | A single enlisted resource gets `commit(xid, onePhase=true)`. No prepare, no log write. |
| Read-only | An RM that made no changes votes `XA_RDONLY` and is left out of phase 2 |
| Presumed abort | No log record needed before the decision. Missing log means roll back. |
| Last Resource Commit (LRCO / LLR) | One **non-XA** resource is prepared last and committed in one phase, so its outcome decides. A useful compromise, but crash windows can leave it inconsistent (Narayana, WebLogic LLR). |

## 6.5 Failure, recovery and heuristics

### Recovery

The TM runs a **recovery manager** that, after a crash:
1. Reads its log for transactions that reached the commit decision.
2. Calls `XAResource.recover()` on each configured resource to list in-doubt `Xid`s.
3. Commits those that have a logged commit decision and rolls back the rest (presumed abort).

Operational requirements:
- **Persistent, durable storage for the TM log** (object store). In Kubernetes use a **StatefulSet + PersistentVolume**, or a JDBC object store. An ephemeral pod filesystem loses in-doubt transactions.
- A **stable, unique node identifier** per TM instance (Narayana `node.identifier`, Atomikos `tm_unique_name`). Two nodes with the same id will **recover each other's transactions wrongly**.
- The DB user needs permission to call recovery. Postgres needs `max_prepared_transactions > 0`. Oracle needs `SELECT` on `DBA_PENDING_TRANSACTIONS` and related grants. MySQL XA has known limitations, so check the version.
- **Scale-down safety:** do not delete a TM node's log while it still has in-doubt transactions.

### Heuristic outcomes

If an RM waits too long in doubt, an operator or the RM itself may decide unilaterally (**heuristic commit or rollback**). When that conflicts with the TM decision you get `HeuristicMixedException`: **atomicity is broken** and a human must reconcile. Monitor for it, alert on it, and keep runbooks.

### Timeouts

- The transaction timeout (TM) should be **less than** the DB lock or statement timeouts and the XA branch timeouts (`XAResource.setTransactionTimeout`). Otherwise the RM aborts first and confuses the outcome.
- Keep XA transactions **short**. Prepared branches hold locks until phase 2.

## 6.6 XA resources in practice

| Resource | XA support |
|----------|-----------|
| PostgreSQL | `PGXADataSource`. Requires `max_prepared_transactions`. |
| Oracle | `OracleXADataSource`. Mature. |
| SQL Server | `SQLServerXADataSource`. Requires enabling the MSDTC/XA stored procedures. |
| MySQL / MariaDB | `MysqlXADataSource`. Works, but with historical edge cases around crash recovery and replication. |
| ActiveMQ Artemis / IBM MQ | Full XA |
| **Kafka** | **No XA**. Kafka transactions are Kafka-only (exactly-once inside Kafka). |
| Most cloud-native stores (DynamoDB, Cosmos, many SaaS APIs, HTTP services) | **No XA** |
| Amazon RDS / Aurora | Postgres XA generally works but needs parameter-group changes. Verify the managed-service limits. |

The ecosystem has moved to **non-XA resources** (Kafka, cloud services, REST APIs). That is the main reason XA is rare in modern microservice architectures. See [08](08-distributed-transactions.md).

## 6.7 JPA ↔ JTA integration

- A `transaction-type="JTA"` persistence unit gets its connections from a **JTA-enlisted data source** (`<jta-data-source>`).
- The container-managed EM **joins** the current JTA transaction. The persistence context is bound to it (via `TransactionSynchronizationRegistry`).
- At `beforeCompletion`, the provider **flushes**. At `afterCompletion`, it clears or detaches the context.
- Application-managed JTA EMs created outside a transaction must call `em.joinTransaction()`. JPA 2.1+ `SynchronizationType.UNSYNCHRONIZED` contexts join only when you ask (useful for wizards and conversations).
- Hibernate setting: `hibernate.transaction.jta.platform` (auto-detected in containers). In Spring + Narayana/Atomikos the starter configures it.

## 6.8 Architect takeaways

- JTA is the **API**. XA/2PC is the **protocol** you pay for only with more than one resource.
- 2PC gives **atomicity**, not availability. It blocks while the coordinator is down and couples the uptime of every participant.
- XA is defensible in a **single deployable** (a monolith or EE app) with **two to three XA-capable resources in one trust and ops domain** (for example DB + IBM MQ in banking). It does not belong across services, clouds or teams.
- If you adopt XA, plan for the TM log, recovery, unique node ids, monitoring of heuristics, and failure tests (kill -9 between prepare and commit) **before** go-live.
