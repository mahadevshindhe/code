# 1. ORM Fundamentals

An ORM converts between a graph of objects in memory and rows in tables, and works out the SQL needed to keep them in step.

## The impedance mismatch

Objects and tables disagree in five places. Every ORM feature exists to bridge one of them.

| Mismatch | Objects | Tables | ORM's answer | What it costs you |
|---|---|---|---|---|
| Identity | `==` and `equals` | primary key | identity map | `equals`/`hashCode` need thought |
| Associations | references, one direction | foreign keys, joinable both ways | owning and inverse sides | forgetting the owning side loses data |
| Navigation | `order.getCustomer().getName()` | one query with joins | lazy loading | N+1 queries |
| Inheritance | subclasses | no equivalent | single table, joined, table per class | nullable columns or extra joins |
| Granularity | many small types (`Money`) | few wide tables | embeddables | little |

## What you gain and give up

**Gain:** less mapping code, change tracking, optimistic locking, portable basic SQL, one place for the mapping.

**Give up:** direct sight of the SQL. That is the central risk: the code reads like memory access while it does network I/O.

A useful rule: *an ORM saves you from writing SQL, not from knowing it.*

## The layers in Java

```text
Spring Data JPA        repositories, derived queries          (convenience)
Jakarta Persistence    EntityManager, JPQL, annotations       (specification)
Hibernate ORM          implementation plus its own features   (provider)
JDBC driver            PreparedStatement, ResultSet           (protocol)
```

Problems usually show up in the top layer and are explained two layers down. Learn to read the SQL log first.

## Where an ORM fits

- **Good fit:** transactional systems that load a few objects, apply rules, and save them.
- **Poor fit:** reporting, bulk ETL, set-based updates, heavily vendor-specific SQL. Use SQL there, in the same application if needed.

## Discussion questions

1. Your team says "the ORM is slow". What three numbers do you ask for first?
2. Which rows of the mismatch table disappear if you use documents instead of tables? Which new problems appear?

**Practise:** [Lab 01](../labs/lab-01-mini-orm/README.md) builds a small ORM on JDBC. **More detail:** [JPA architecture](../../jpa-and-jta/01-jpa-architecture.md).
