# 6. ORM in the Application Architecture

## Where entities may go

```text
Controller ──DTO──► Application service ──entity──► Domain
                      (transaction boundary)          │
                              └────── Repository ─────┘
```

- The **application service** owns the transaction. Repositories are too fine, controllers too coarse.
- Entities **do not leave** the service. Returning them from an API couples clients to your schema, triggers lazy loading during serialisation, and can expose fields by accident.
- Never bind a request body straight to an entity. A caller could set fields such as `status` or `ownerId`.
- Switch off Open Session in View (`spring.jpa.open-in-view=false`) so all SQL runs inside the service.

## One model or two?

| Option | What | Choose when |
|---|---|---|
| Entity is the domain model | JPA annotations on domain classes | default for most systems |
| Separate domain and persistence models | mapper between them | complex domain, or a legacy schema you cannot change |

Separate models are the purist reading of hexagonal architecture. You pay with a mapper per aggregate, and you lose dirty checking across it. Ask what the separation protects you from before accepting that.

## CQRS, by degree

| Level | Write side | Read side | Consistency |
|---|---|---|---|
| 1 | entities | projections on the same tables | immediate |
| 2 | entities | views or materialized views | immediate, or on refresh |
| 3 | entities plus events | separate store such as Elasticsearch | eventual |

**Start at level 1.** It removes most entity-loading problems with no new infrastructure. Move to 2 or 3 only when a measured need appears. Level 3 also needs reliable event delivery, such as an [outbox](../../jpa-and-jta/08-distributed-transactions.md).

## Microservices

- One service owns each table. Sharing tables, or an entity library, between services shares the schema.
- Associations stop at the service boundary. Use ids, and copy the few fields you need.
- Keep a transaction inside one service. Across services, use sagas.

## Testing persistence

| Test | Database | Proves |
|---|---|---|
| Domain rules | none | behaviour |
| Mapping and queries | the real engine, in Testcontainers | SQL, constraints, locking |
| Statement counts | any | no N+1 regressions |

H2 is fine for learning ORM behaviour. It does not reproduce PostgreSQL locking, types or query plans, so do not rely on it to validate a production system.

## Discussion questions

1. A team wants separate domain and JPA models "for clean architecture". What evidence would persuade you?
2. Two services read the same `customer` table. Describe a migration path to single ownership.

**Practise:** [Lab 07](../labs/lab-07-cqrs/README.md).
