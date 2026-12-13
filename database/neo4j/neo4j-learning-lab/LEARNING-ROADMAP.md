# Learning Roadmap (6 weeks, about 6-8 hours per week)

Each week has **reading**, **labs**, **exercises** and a **checkpoint**. Tick the checkpoint before moving on. Every lab was executed against Neo4j 5.26.35 Community, and its expected output is recorded in the lab README.

---

## Week 1: Graph database fundamentals and Cypher

**Goal:** think in nodes and relationships; read and write basic Cypher.

| Type | Item |
|---|---|
| Read | [01 Fundamentals](docs/01-graph-database-fundamentals.md), [02 Architecture](docs/02-neo4j-architecture.md), [03 Property graph](docs/03-property-graph-model.md), [04 Nodes & relationships](docs/04-nodes-and-relationships.md), [05 Cypher](docs/05-cypher-query-language.md) (CREATE to aggregations) |
| Lab | [Lab 01](labs/lab-01-neo4j-docker-setup/README.md) (just get Neo4j running), [Lab 02](labs/lab-02-first-cypher-queries/README.md) |

**Exercises**
1. Draw your current project's domain as a graph on paper. Which tables become relationships?
2. Complete the Lab 02 exercises (manager with OPTIONAL MATCH, shared skills).
3. Explain index-free adjacency to a colleague in 2 minutes.

**Checkpoint**
- [ ] Neo4j runs in Docker; you used Browser and cypher-shell
- [ ] You can write CREATE / MATCH / WHERE / MERGE / SET / DETACH DELETE without notes
- [ ] You can explain why a 4-hop query is cheaper in Neo4j than in SQL

---

## Week 2: Data modeling and the Docker-based setup

**Goal:** design a graph model from questions; master the local environment.

| Type | Item |
|---|---|
| Read | [06 Data modeling](docs/06-data-modeling.md), [07 Indexes & constraints](docs/07-indexes-and-constraints.md) |
| Lab | [Lab 01](labs/lab-01-neo4j-docker-setup/README.md) in depth (persistence, `down` vs `down -v`, troubleshooting), [Lab 03](labs/lab-03-graph-data-modeling/README.md) |

**Exercises**
1. Model product reviews (Lab 03, exercise 1) and justify relationship vs node.
2. Take one of your relational schemas and translate it using the table in doc 06.
3. Break the setup on purpose (short password, port clash) and fix it using the troubleshooting table.

**Checkpoint**
- [ ] Seed data survives `docker compose down` + `up -d`
- [ ] You can decide property vs node vs relationship and explain why
- [ ] Every label in your model has a uniqueness constraint on its business key

---

## Week 3: Spring Boot integration and CRUD

**Goal:** run the Customer Relationship Graph Service and understand every layer.

| Type | Item |
|---|---|
| Read | [08 Spring Data Neo4j](docs/08-spring-data-neo4j.md), [architecture/neo4j-spring-boot-architecture.md](architecture/neo4j-spring-boot-architecture.md) |
| Lab | [Lab 04](labs/lab-04-spring-boot-integration/README.md), [Lab 05](labs/lab-05-crud-operations/README.md), [Lab 08](labs/lab-08-spring-data-neo4j-repositories/README.md) |

**Exercises**
1. Turn on `org.springframework.data.neo4j.cypher=DEBUG` and map each generated statement to `crud-equivalents.cypher`.
2. Add `findByAddressCity` (Lab 08 exercise) with a test.
3. Read ADR-003 and explain why mapping `Set<Customer> friends` would be dangerous.

**Checkpoint**
- [ ] `/actuator/health` shows Neo4j UP
- [ ] All CRUD endpoints work; duplicate email returns 409; a stale update returns 409
- [ ] You can explain what `save()` does to mapped relationships

---

## Week 4: Graph traversal and advanced Cypher

**Goal:** write traversals, recommendations and analytical queries, and expose them via the API.

| Type | Item |
|---|---|
| Read | [05 Cypher](docs/05-cypher-query-language.md) (variable length, shortest path, subqueries), [10 Performance](docs/10-performance-and-optimization.md) (traversal optimization) |
| Lab | [Lab 06](labs/lab-06-relationships-and-traversal/README.md), [Lab 07](labs/lab-07-complex-cypher-queries/README.md), [Lab 09](labs/lab-09-custom-cypher-queries/README.md) |

**Exercises**
1. Lab 06: "exactly 3 hops" and "degrees of separation for all pairs".
2. Lab 07: top customer per category, and customers who bought all books.
3. Lab 09: add `GET /api/products/search?q=` on the full-text index.
4. Reproduce the relationship-uniqueness bug from Lab 09, and explain it in your own words.

**Checkpoint**
- [ ] You can write variable-length and shortest-path queries with bounds
- [ ] You know when to use `@Query` and when to use `Neo4jClient`
- [ ] You can explain why the single-pattern recommendation query is wrong

---

## Week 5: Enterprise use cases and architecture

**Goal:** apply graphs to real problems, and place Neo4j in an enterprise architecture.

| Type | Item |
|---|---|
| Read | [14 vs relational](docs/14-neo4j-vs-relational-database.md), [15 Enterprise patterns](docs/15-enterprise-architecture-patterns.md), [architecture/](architecture/) (all of it, including the ADRs and diagrams) |
| Use cases | All 7 in [use-cases/](use-cases/): load each dataset, run `queries.cypher`, call the API |
| Lab | [Lab 13](labs/lab-13-rest-api-integration/README.md) (whole API via Swagger and Postman) |

**Exercises**
1. Fraud: add a `(:Person)-[:LIVES_AT]->(:Address)` identifier and extend the ring query.
2. IAM: add a `DENIES` relationship, and change the permission query so deny wins.
3. Dependency analysis: model library *versions* and query "affected by CVE in log4j-core < 2.17".
4. Write an ADR for introducing Neo4j into one of your real systems, using the decision checklist in doc 15.

**Checkpoint**
- [ ] For each use case you can name the key modeling decision (for example "identifiers are nodes")
- [ ] You can draw the CQRS/CDC pattern and explain idempotent ingestion
- [ ] Your ADR is written

---

## Week 6: Performance, security, testing and production readiness

**Goal:** make it production-grade.

| Type | Item |
|---|---|
| Read | [09 Transactions](docs/09-transactions-and-consistency.md), [10 Performance](docs/10-performance-and-optimization.md), [11 Security](docs/11-security-and-governance.md), [12 Backup](docs/12-backup-and-recovery.md), [13 Scaling](docs/13-scaling-and-deployment.md), [enterprise-deployment.md](architecture/enterprise-deployment.md), [16 Interview questions](docs/16-interview-questions.md) |
| Lab | [Lab 10](labs/lab-10-transactions/README.md), [Lab 11](labs/lab-11-indexing-and-performance/README.md), [Lab 12](labs/lab-12-testcontainers/README.md) |

**Exercises**
1. Lab 10: reproduce a lock wait with two cypher-shell sessions.
2. Lab 11: reproduce the 45 019 vs 1 667 db-hits measurement; add a text index and profile `CONTAINS`.
3. Lab 12: write `ProductRepositoryIT`.
4. Doc 12: dump the database, `down -v`, restore, and verify the counts.
5. Fill in the production readiness checklist (doc 15) for the sample service.
6. Answer the 30 interview questions in doc 16 out loud, without notes.

**Checkpoint**
- [ ] `mvn verify` is green (including `CypherScriptsIT`)
- [ ] You restored a backup successfully
- [ ] You can size memory and the connection pool for a given workload
- [ ] You can list the Community vs Enterprise differences and when each matters

---

## Progress log

Lab execution status in this repository, verified against Neo4j 5.26.35 Community on Docker Desktop (Windows 11):

| Lab | Code compiles | Cypher verified | Docs updated | How to run |
|---|---|---|---|---|
| 01 Docker setup | n/a | ✓ | ✓ | `docker compose up -d`, then `-f /labs/lab-01.../verify-installation.cypher` |
| 02 First Cypher | n/a | ✓ | ✓ | `-f /labs/lab-02-first-cypher-queries/first-queries.cypher` |
| 03 Modeling | n/a | ✓ | ✓ | `-f /labs/lab-03-graph-data-modeling/modeling.cypher` |
| 04 Spring Boot | ✓ | n/a | ✓ | `mvn spring-boot:run` |
| 05 CRUD | ✓ (tests) | ✓ | ✓ | REST calls + `crud-equivalents.cypher` |
| 06 Traversal | ✓ (tests) | ✓ | ✓ | `traversal.cypher` + graph APIs |
| 07 Complex Cypher | n/a | ✓ | ✓ | `complex-queries.cypher` |
| 08 Repositories | ✓ (`CustomerRepositoryIT`) | ✓ | ✓ | `mvn verify -Dit.test=CustomerRepositoryIT` |
| 09 Custom queries | ✓ | ✓ | ✓ | `custom-queries.cypher` |
| 10 Transactions | ✓ (rollback IT) | ✓ | ✓ | `transactions.cypher` + `POST /api/orders` |
| 11 Indexing | n/a | ✓ (measured) | ✓ | `indexing-and-performance.cypher` |
| 12 Testcontainers | ✓ | ✓ (all files) | ✓ | `mvn verify` |
| 13 REST API | ✓ (`CustomerApiIT`) | ✓ | ✓ | Swagger / Postman |
