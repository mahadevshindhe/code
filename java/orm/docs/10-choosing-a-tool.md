# 10. Choosing a Persistence Tool

## The options

| Tool | Idea | Strong at | Weak at |
|---|---|---|---|
| Hibernate / JPA | track objects, generate SQL | rich domain models, writes | hidden SQL, learning curve |
| Spring Data JDBC | aggregates, no lazy loading or dirty checking | simple, predictable DDD | rewrites child collections on save |
| jOOQ | type-safe SQL, code generated from the schema | complex queries, reporting | no change tracking; commercial licence for some databases |
| MyBatis | you write SQL, it maps results | legacy schemas, DBA-owned SQL | much SQL to maintain, checked at run time |
| `JdbcClient` | thin layer over JDBC | small services, few queries | manual mapping |

## The same query in four styles

```java
// JPA: checked against entities at startup when it is a repository @Query
em.createQuery("select o from SalesOrder o where o.customer = :c", SalesOrder.class)
  .setParameter("c", name).getResultList();

// jOOQ: checked against the schema at compile time
dsl.selectFrom(SALES_ORDER).where(SALES_ORDER.CUSTOMER.eq(name)).fetchInto(OrderRow.class);

// MyBatis: a mapper interface method
@Select("select id, customer from sales_order where customer = #{name}")
List<OrderRow> findByCustomer(String name);

// Spring JdbcClient
jdbc.sql("select id, customer from sales_order where customer = :c")
    .param("c", name).query(OrderRow.class).list();
```

In MyBatis, `#{name}` binds a parameter, while `${name}` pastes text into the SQL and allows SQL injection.

## Decision guide

```text
Mostly writes with business rules?
├─ yes ─ complex object graphs? ── yes ─► JPA / Hibernate
│                                └ no ──► Spring Data JDBC, or JPA
└─ no ── complex SQL or reporting? ─ yes ─► jOOQ (or MyBatis if DBAs own the SQL)
                                   └ no ──► JdbcClient
```

**Combining is normal.** JPA for commands and jOOQ or `JdbcClient` for reports works well, and both can share a transaction under Spring's `JpaTransactionManager` on the same `DataSource`. Flush JPA changes before the SQL reads them.

## Criteria worth scoring

1. Shape of the work: object graphs or result sets?
2. What the team can debug at 3 a.m.
3. Who owns the schema, and can it change?
4. Database features you rely on
5. Licence and support
6. Cost of leaving: how much code depends on the tool?

"We might switch databases" is usually a weak argument. "We must support three databases today" is a strong one.

## Record the decision

Use the [ADR template](adr-template.md). The rejected options and the conditions for revisiting are the parts your successors will need.

**More detail:** [architect checklist and Q&A](../../jpa-and-jta/09-architect-checklist-and-qa.md).
