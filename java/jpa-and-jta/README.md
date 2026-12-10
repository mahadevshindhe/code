# JPA & JTA: Notes for a Java Solution Architect

Notes on **Jakarta Persistence (JPA)** and **Jakarta Transactions (JTA)**. They cover how the APIs work, which design decisions matter, how things fail in production, and what to put in an architecture review.

Versions: **Jakarta EE 10/11** (JPA 3.1/3.2, JTA 2.0), **Hibernate 6.x/7.x**, **Spring Boot 3.x/4.x**, Java 21+.
`javax.persistence` / `javax.transaction` became `jakarta.*` in Jakarta EE 9. Everything below uses `jakarta.*`.

---

## Reading order

| # | File | What it covers |
|---|------|----------------|
| 1 | [01-jpa-architecture.md](01-jpa-architecture.md) | Spec vs provider, EntityManagerFactory, EntityManager, persistence context, entity lifecycle, flush, dirty checking |
| 2 | [02-jpa-mapping.md](02-jpa-mapping.md) | Entities, ID generation, relationships, owning side, cascades, orphan removal, inheritance, embeddables, converters |
| 3 | [03-jpa-querying-and-fetching.md](03-jpa-querying-and-fetching.md) | JPQL, Criteria, native SQL, projections, fetch types, N+1, entity graphs, pagination |
| 4 | [04-jpa-concurrency-and-caching.md](04-jpa-concurrency-and-caching.md) | Optimistic and pessimistic locking, isolation, first- and second-level cache, query cache |
| 5 | [05-jpa-performance-and-pitfalls.md](05-jpa-performance-and-pitfalls.md) | Batching, bulk operations, Open Session in View, connection pools, a catalog of anti-patterns |
| 6 | [06-jta-architecture.md](06-jta-architecture.md) | JTA roles, UserTransaction, TransactionManager, XA, two-phase commit, recovery, heuristics |
| 7 | [07-declarative-transactions.md](07-declarative-transactions.md) | `@Transactional` (Jakarta and Spring), EJB CMT, propagation, isolation, rollback rules, proxy traps |
| 8 | [08-distributed-transactions.md](08-distributed-transactions.md) | XA vs non-XA, Spring Boot with Narayana/Atomikos, Saga, Transactional Outbox, idempotency |
| 9 | [09-architect-checklist-and-qa.md](09-architect-checklist-and-qa.md) | Decision matrices, review checklist, interview Q&A |

---

## The core idea in one picture

```
            ┌──────────────────────── Application code ────────────────────────┐
            │  @Transactional service  ──►  EntityManager (persistence context)  │
            └───────────────┬───────────────────────────────┬───────────────────┘
                            │ JTA: begin/commit/rollback     │ JPA: entities ↔ SQL
                            ▼                                ▼
                 ┌─────────────────────┐          ┌─────────────────────┐
                 │ Transaction Manager │◄────────►│ JPA provider        │
                 │ (Narayana, Atomikos,│ enlists  │ (Hibernate,         │
                 │  app-server TM)     │ resources│  EclipseLink)       │
                 └─────────┬───────────┘          └──────────┬──────────┘
                           │ XA / local                      │ JDBC
                           ▼                                 ▼
                   ┌──────────────┐  ┌──────────────┐  ┌──────────────┐
                   │ JMS broker   │  │ Database B   │  │ Database A   │
                   └──────────────┘  └──────────────┘  └──────────────┘
```

- **JPA** answers *how objects map to rows and how changes are tracked*.
- **JTA** answers *where the unit of work starts and ends, and how one or more resources commit together*.
- The **persistence context** is tied to the transaction. That is why the two specs are studied together.

## Ten things to remember

1. The persistence context is a **unit of work plus an identity map**. One entity instance per row per context.
2. Changes to managed entities are written by **dirty checking at flush**, not when you call `save()`.
3. Every `@ManyToOne` / `@OneToOne` is **EAGER by default**. Set them to `LAZY`.
4. Most performance problems come from **N+1 queries**. Fix them with fetch joins, entity graphs or batch fetching, chosen per use case.
5. Use **optimistic locking (`@Version`)** by default. Use pessimistic locks only for short, contended critical sections.
6. `@Transactional` works through a **proxy**. Self-invocation and private methods skip it.
7. Spring rolls back on **unchecked exceptions only** by default. Checked exceptions commit unless you configure otherwise.
8. **XA/2PC** gives atomicity across resources. It costs latency and recovery complexity, and needs an XA-capable driver plus a transaction log.
9. Across microservices, use **Saga + Transactional Outbox + idempotent consumers**, not XA.
10. Keep transactions **short** and never make remote calls inside one.
