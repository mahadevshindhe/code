# 9. Architect Checklist, Decision Matrices and Q&A

[← Distributed Transactions](08-distributed-transactions.md) · [Index](README.md)

## 9.1 Architecture review checklist

### Persistence design
- [ ] Aggregates identified. Cascades and transactions stay inside one aggregate. Other aggregates referenced by id.
- [ ] All to-one associations LAZY. No EAGER collections.
- [ ] Fetch plans per use case (fetch joins, entity graphs). `default_batch_fetch_size` as a safety net.
- [ ] Read paths use DTO projections, `readOnly` transactions, and possibly a replica.
- [ ] Entities never leave the service layer (no entities in REST or messaging contracts).
- [ ] ID strategy supports batching (`SEQUENCE` / UUIDv7). `allocationSize` aligned.
- [ ] `@Version` on concurrently updated aggregates. Conflict handling defined (retry or 409).
- [ ] Schema managed by Flyway/Liquibase. `ddl-auto` = `validate` or `none`.
- [ ] Indexes on FKs and on query predicates and sort columns. Query plans reviewed for hot queries.
- [ ] L2 cache only for read-mostly data, with a clustered invalidation strategy.

### Transactions
- [ ] Transaction boundary at the application service. One use case = one transaction.
- [ ] No remote calls (HTTP, gRPC, broker sends) inside DB transactions.
- [ ] Rollback rules explicit for checked exceptions.
- [ ] No `@Transactional` on private or self-invoked methods. Code reviews or ArchUnit rules enforce this.
- [ ] `REQUIRES_NEW` usage justified and the pool sized for it.
- [ ] Transaction and lock timeouts set. Pessimistic locks have timeouts.
- [ ] OSIV disabled.

### Distributed consistency
- [ ] Dual writes eliminated (outbox, or XA where justified).
- [ ] Consumers idempotent (inbox table or natural idempotency).
- [ ] Sagas: compensations defined, idempotent, monitored. Stuck-saga alerting.
- [ ] If XA: persistent TM log, unique node ids, recovery tested with kill -9, heuristic alerts, runbook.

### Operations
- [ ] Pool size × instances ≤ DB connection limit. Connection proxy if autoscaling.
- [ ] Metrics: pool usage, transaction duration, slow queries, optimistic-lock failure rate, outbox lag.
- [ ] Integration tests on the real DB engine (Testcontainers). Query-count assertions on critical paths.

## 9.2 Decision matrices

### Transaction manager

| Scenario | Choice |
|----------|--------|
| Spring Boot service, one DB | `JpaTransactionManager` (default) |
| Spring Boot, one DB + Kafka | `JpaTransactionManager` + **outbox** |
| Spring Boot, two DBs, must be atomic | `JtaTransactionManager` + Narayana/Atomikos + XA data sources |
| Jakarta EE server | Container JTA, `@Transactional` / EJB CMT |
| Quarkus | Narayana (built in), `@Transactional` |
| Reactive stack | `R2dbcTransactionManager` / Hibernate Reactive. No JTA. |

### Locking

| Scenario | Choice |
|----------|--------|
| General updates | `@Version` optimistic |
| Long user edits over REST | `@Version` + ETag / If-Match |
| Hot counter / stock | Atomic conditional UPDATE or `PESSIMISTIC_WRITE` with a timeout |
| Worker queue in the DB | `FOR UPDATE SKIP LOCKED` |
| Uniqueness invariant | DB unique constraint |

### Data access technology

| Need | Choice |
|------|--------|
| Rich domain, aggregates, moderate volume | JPA/Hibernate |
| Simple aggregates, explicit SQL | Spring Data JDBC |
| Complex SQL, reporting | jOOQ / native SQL / MyBatis |
| Bulk ETL | JDBC batch / Spring Batch / DB tools |
| Reactive end to end | R2DBC |

## 9.3 Interview and design Q&A

**Q1. What is the persistence context and why does it matter?**
It is the set of managed entity instances inside an `EntityManager`. It acts as an identity map (one instance per row) and a unit of work (changes tracked and flushed by dirty checking). Its scope is normally the transaction, so it determines when lazy loading works, when changes are written, and how much memory a transaction uses.

**Q2. `persist` vs `merge`?**
`persist` makes a *new* instance managed (INSERT at flush). `merge` copies the state of a detached or new instance onto a managed instance and **returns that instance**. The argument stays detached. Use `persist` for new entities. Avoid `merge` unless you are reattaching detached state.

**Q3. Why does `LazyInitializationException` happen and how do you fix it properly?**
A lazy association is accessed after the persistence context closed. Fix it by fetching what the use case needs inside the transaction (fetch join, entity graph, DTO projection). Workarounds such as OSIV, EAGER or `hibernate.enable_lazy_load_no_trans` hide the problem and hurt performance.

**Q4. Explain N+1 and three ways to solve it.**
One query loads N parents, then accessing an association runs one query per parent. Solutions: `join fetch` / an entity graph (one query), batch fetching (`@BatchSize`, N/batch queries), DTO projection (no association loading at all).

**Q5. Optimistic vs pessimistic locking?**
Optimistic: a version check at update time. No locks held, conflicts detected at commit, retry or report. It scales and works across detached edits. Pessimistic: `SELECT … FOR UPDATE` holds DB locks until commit. Use it for short, highly contended critical sections. Always set a timeout.

**Q6. Why are checked exceptions not rolled back by default in Spring?**
It follows the EJB convention: checked exceptions represent recoverable *business* outcomes where the caller might still want to commit. Configure `rollbackFor`, or use unchecked exceptions for failures that should roll back.

**Q7. Why might `@Transactional` not work?**
Self-invocation, private or final methods, a bean not managed by Spring, work on another thread, or the wrong transaction manager. All of these bypass the proxy or the thread-bound transaction.

**Q8. What does `REQUIRES_NEW` actually do, and what's the risk?**
It suspends the current transaction and runs a new, independent one on a new connection. Risks: pool deadlock under load (two connections per request), and partial commits when the outer transaction rolls back.

**Q9. Explain 2PC and its weaknesses.**
Phase 1: the TM asks every resource to prepare (vote). Phase 2: after durably logging the decision, the TM tells every resource to commit (or roll back on any no vote). Weaknesses: it blocks while the coordinator is down (participants hold locks in doubt), latency and log I/O, every resource must support XA, and heuristic outcomes need manual repair. It couples the availability of every participant.

**Q10. What is a heuristic outcome?**
A resource unilaterally committed or rolled back an in-doubt branch, against the TM's eventual decision. `HeuristicMixedException` means atomicity was violated and manual reconciliation is needed.

**Q11. How do you reliably publish an event when a DB row changes?**
Transactional outbox: write the event to an outbox table in the same local transaction, then publish it asynchronously (polling relay or CDC/Debezium). Delivery is at least once, so consumers dedupe by event id.

**Q12. Saga: orchestration or choreography?**
Choreography for short, simple flows with loosely coupled teams. Orchestration (Temporal, Camunda, or a state machine) for multi-step flows with branching, timeouts and compensations, where you need visibility and central control. In both, every step is a local transaction plus the outbox, and compensations are idempotent business operations.

**Q13. How would you design order placement across Order, Payment and Inventory services?**
Order service: local transaction creates the order in `PENDING` plus an outbox event. An orchestrator (or the events themselves) asks Payment to authorize and Inventory to reserve. Each runs its own local transaction with an inbox for idempotency, and publishes its result through the outbox. On success, approve the order. On failure, compensate (void the authorization, release the reservation) and reject the order. Add timeouts, retries, DLQs, correlation ids and saga monitoring. No XA.

**Q14. When would you still choose XA today?**
Inside one application that must atomically update a small number of XA-capable resources under a strict regulatory or domain requirement (for example DB + IBM MQ in payments), with an ops team able to run TM recovery. Never across microservices or with Kafka or cloud-native resources.

**Q15. How do JPA and JTA interact?**
A JTA persistence unit uses a JTA-enlisted DataSource. The container-managed EM joins the active JTA transaction. The provider registers a `Synchronization` that flushes in `beforeCompletion` and clears the context in `afterCompletion`. The TM coordinates the commit with any other enlisted resources.

**Q16. How do virtual threads affect JPA/JTA design?**
Thread-bound transactions still work, because each virtual thread has its own thread-locals. But the bottleneck moves to the **connection pool and the database**. Thousands of virtual threads will queue on Hikari. Bound concurrency explicitly, keep transactions short, and watch for pinning (`synchronized` around blocking JDBC calls on older driver or JDK versions; JDK 24+ removes most of the monitor pinning).

**Q17. How do you make the L2 cache safe in a cluster?**
Use a clustered or invalidating cache provider (Infinispan, Hazelcast). Ensure every write to the cached tables goes through JPA. Use `READ_WRITE` or `TRANSACTIONAL` strategies. Restrict caching to read-mostly entities. Otherwise, use an application-level cache with explicit invalidation via events.

**Q18. How do you test persistence code effectively?**
Testcontainers with the production DB engine. Tests that flush and clear before assertions, or that run without a test-managed transaction. Query-count assertions for N+1 regressions. Concurrency tests for locking. Migration tests (Flyway) in CI. For XA, fault-injection tests that kill the process between prepare and commit.

## 9.4 Glossary

| Term | Meaning |
|------|---------|
| Persistence context | Set of managed entities. Identity map + unit of work. |
| Flush | Synchronizing pending changes to the DB (SQL execution, not commit) |
| Dirty checking | Detecting changed managed entities at flush |
| Detached | Formerly managed entity whose context is closed |
| Owning side | The side of an association that controls the FK |
| Aggregate | DDD consistency boundary. One transaction, one cascade scope. |
| RM / TM | Resource manager (DB, broker) / transaction manager (coordinator) |
| XA | X/Open protocol between TM and RMs |
| Xid | Global transaction id + branch qualifier |
| 2PC | Two-phase commit: prepare, then commit |
| In-doubt | Prepared branch waiting for the TM decision |
| Heuristic | Unilateral outcome by an RM that may contradict the TM |
| Outbox / Inbox | Tables that give reliable publishing / idempotent consumption |
| Saga | Sequence of local transactions with compensations |
| TCC | Try-Confirm/Cancel reservation protocol |

## 9.5 Further reading

- Jakarta Persistence 3.2 specification: https://jakarta.ee/specifications/persistence/3.2/
- Jakarta Transactions 2.0 specification: https://jakarta.ee/specifications/transactions/2.0/
- Hibernate ORM User Guide: https://hibernate.org/orm/documentation/
- Spring Framework, Transaction Management: https://docs.spring.io/spring-framework/reference/data-access/transaction.html
- Narayana documentation: https://narayana.io/documentation/
- *High-Performance Java Persistence*, Vlad Mihalcea
- *Microservices Patterns*, Chris Richardson (Saga, Outbox)
- *Designing Data-Intensive Applications*, Martin Kleppmann (transactions, isolation, 2PC)
