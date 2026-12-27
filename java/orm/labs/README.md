# ORM Labs

Each lab is a small working solution plus a test class. The tests state what must be true, so they are also the exercises.

## Prerequisites

- JDK 21+, Maven 3.9+
- Docker Desktop running for labs 05, 08, 09 and 10. Testcontainers starts and removes the databases (`postgres:18.7-alpine`, `mongo:8.0`), so there is nothing to configure.

```bash
mvn test                                                   # all labs
mvn test -pl lab-04-fetching                               # one lab
mvn test -pl lab-04-fetching -Dtest='AuthorQueriesTest#naive*'   # one test
mvn test -pl lab-04-fetching -Dhibernate.show_sql=true     # print the SQL (Hibernate labs 02-07)
```

## Labs

| Lab | Database | What the tests prove |
|---|---|---|
| [01 Mini ORM](lab-01-mini-orm/README.md) | H2 | identity map, snapshots and unit of work, hand-built on JDBC |
| [02 Lifecycle](lab-02-lifecycle/README.md) | H2 | when changes are written, and when they are lost |
| [03 Mapping](lab-03-mapping/README.md) | H2 | aggregates, value objects, inheritance |
| [04 Fetching](lab-04-fetching/README.md) | H2 | N+1 counted, then fixed four ways; paging |
| [05 Locking](lab-05-locking/README.md) | PostgreSQL | a lost update, and how to stop it |
| [06 Caching and batching](lab-06-caching-batching/README.md) | H2 | cache hits, stale caches, ids that block batching |
| [07 CQRS](lab-07-cqrs/README.md) | H2 | entities for writes, projections for reads |
| [08 Spring Data JPA](lab-08-spring-data-jpa/README.md) | PostgreSQL | repositories, Flyway, tenant isolation and its gap |
| [09 Reactive R2DBC](lab-09-reactive-r2dbc/README.md) | PostgreSQL | life without a persistence context |
| [10 Document mapping](lab-10-document-mapping/README.md) | MongoDB | embedding, atomic updates, schema evolution |

## How to work through a lab

1. Read the linked document, then the test names.
2. Predict each result before running the tests. Wrong predictions are where the learning is.
3. Empty a method in `src/main`, watch the tests fail, and write it yourself. `git diff` shows the reference.
4. Do the "Break it" steps, then restore the code with git.
5. Answer the architect questions out loud, as if in a review.

Library versions come from the Spring Boot BOM in [pom.xml](pom.xml), including for labs that do not use Spring.
