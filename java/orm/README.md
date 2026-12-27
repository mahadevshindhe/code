# ORM for Java Solution Architects

Object-Relational Mapping (ORM), from the patterns inside it to the decisions you have to defend in a design review. Short documents explain each topic, and ten runnable labs prove the claims with tests.

This builds on the notes in [`../jpa-and-jta`](../jpa-and-jta/README.md), which cover the JPA and JTA APIs in detail. Here the focus is on patterns, trade-offs and measured behaviour.

## Structure

```text
orm/
├── README.md
├── docs/                         concepts, trade-offs, decision guides
│   ├── 01 … 10                   one topic per file
│   └── adr-template.md           record your persistence decision
└── labs/                         Maven multi-module project, one module per lab
    ├── lab-01 … lab-04, 06, 07   in-memory H2, no Docker
    └── lab-05, 08, 09, 10        PostgreSQL or MongoDB through Testcontainers
```

## Learning path

| # | Read | Then do | Question you can answer afterwards |
|---|---|---|---|
| 1 | [Fundamentals](docs/01-fundamentals.md) | [Lab 01](labs/lab-01-mini-orm/README.md) | What does an ORM do that JDBC does not? |
| 2 | [Patterns](docs/02-patterns.md) | [Lab 02](labs/lab-02-lifecycle/README.md) | Why was my change saved without `save()`, or lost? |
| 3 | [Mapping and aggregates](docs/03-mapping-and-aggregates.md) | [Lab 03](labs/lab-03-mapping/README.md) | Which associations should exist at all? |
| 4 | [Fetching and performance](docs/04-fetching-and-performance.md) | [Lab 04](labs/lab-04-fetching/README.md) | How many SQL statements does this screen cost? |
| 5 | [Concurrency and caching](docs/05-concurrency-and-caching.md) | [Lab 05](labs/lab-05-locking/README.md), [Lab 06](labs/lab-06-caching-batching/README.md) | What happens when two users save at once? |
| 6 | [Architecture](docs/06-architecture.md) | [Lab 07](labs/lab-07-cqrs/README.md) | Where do entities stop and DTOs begin? |
| 7 | [Spring Data JPA, migrations, multi-tenancy](docs/07-spring-data-jpa.md) | [Lab 08](labs/lab-08-spring-data-jpa/README.md) | What does the repository layer hide? |
| 8 | [Reactive data access](docs/08-reactive.md) | [Lab 09](labs/lab-09-reactive-r2dbc/README.md) | Is reactive worth losing the ORM? |
| 9 | [Document mapping](docs/09-document-mapping.md) | [Lab 10](labs/lab-10-document-mapping/README.md) | When is a document a better fit than tables? |
| 10 | [Choosing a tool](docs/10-choosing-a-tool.md) | [ADR template](docs/adr-template.md) | Hibernate, jOOQ, MyBatis or JDBC, and why? |

Short on time? Do 2, 4 and 5. They cover the causes of most ORM production incidents.

## Setup

- JDK 21 or later, Maven 3.9 or later
- Docker Desktop running, for labs 05, 08, 09 and 10

```bash
cd labs
mvn test                               # everything
mvn test -pl lab-04-fetching           # one lab
```

See [labs/README.md](labs/README.md) for how to work through a lab.
