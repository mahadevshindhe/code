# 14: Neo4j vs MySQL, PostgreSQL and MongoDB

## 1. What is it?

A decision-oriented comparison of Neo4j with the databases Java teams already run.

## 2. Why do we need it?

"Should this be in Neo4j?" is the architect's question. The honest answer is usually "this part of it". Knowing the strengths and costs of each store prevents both under-use and over-use of graphs.

## 3. How do they work internally (in one line each)?

| Database | Data model | Relationship resolution | Query language |
|---|---|---|---|
| **MySQL (InnoDB)** | Tables, clustered on the PK | Join via B-tree index lookups | SQL |
| **PostgreSQL** | Tables (heap) + rich types (JSONB, arrays) | Join (hash, merge, nested loop) via indexes; recursive CTEs | SQL |
| **MongoDB** | JSON documents in collections | Embedding, or `$lookup` / `$graphLookup` at query time | MQL / aggregation pipeline |
| **Neo4j** | Property graph | **Stored pointers** (index-free adjacency) | Cypher / GQL |

## 4. Important concepts: side by side

| Criterion | MySQL / PostgreSQL | MongoDB | Neo4j |
|---|---|---|---|
| Best at | Transactions on structured data, reporting, aggregation | Self-contained aggregates, flexible documents, horizontal scale | Connected data, multi-hop, paths, patterns |
| Multi-hop (3+ joins) | Degrades with table size and depth | `$graphLookup`: limited, memory-bound | Proportional to the visited subgraph |
| Variable depth | `WITH RECURSIVE`, hard to optimise | `$graphLookup` maxDepth | Native `*1..n`, `SHORTEST` |
| Schema | Strict DDL | Flexible (optional JSON Schema validation) | Optional (constraints) |
| ACID | Yes | Yes (multi-document since 4.0) | Yes |
| Horizontal write scale | Via extensions (Citus, Vitess) | Native sharding | Single leader per DB |
| Aggregation / analytics | Excellent | Good | Adequate (GDS for graph algorithms) |
| Ecosystem / skills | Ubiquitous | Wide | Smaller, growing (GQL standard) |
| Spring support | Spring Data JPA/JDBC | Spring Data MongoDB | Spring Data Neo4j |

## 5. Architecture explanation: the same question in four stores

*"Products bought by customers who bought what Alice bought"*:

- **SQL:** `order_line ⋈ orders ⋈ customer ⋈ orders ⋈ order_line ⋈ product`: 5 joins, each an index lookup per intermediate row.
- **MongoDB:** an aggregation pipeline with several `$lookup` stages over orders and products, or embedded denormalised purchase arrays that you must keep in sync.
- **Neo4j:** one pattern, `(alice)-[:PLACED]->()-[:CONTAINS]->(p)<-[:CONTAINS]-()<-[:PLACED]-(peer)-[:PLACED]->()-[:CONTAINS]->(rec)` (written as two MATCHes; see Lab 09), where each hop is a pointer.

## 6. Real-world use cases: where each wins

| Use case | Best fit |
|---|---|
| Orders, invoices, ledgers | PostgreSQL / MySQL |
| Product catalogue with variable attributes | MongoDB or PostgreSQL JSONB |
| User sessions, cache | Redis |
| Fraud rings, recommendations, IAM paths, impact analysis | **Neo4j** |
| Full-text search at scale | Elasticsearch / OpenSearch (Neo4j full-text for modest needs) |
| BI, reporting | Warehouse (Snowflake, BigQuery) |

## 7. When Neo4j is a good choice

- The core queries traverse **3+ hops**, or **variable depth**.
- The value is in **relationships** that change often (new relationship types appear).
- You need **paths and explanations** ("why is this flagged?").
- The data is **highly connected and non-uniform** (social, networks, hierarchies with exceptions).

## 8. When Neo4j is NOT a good choice

- Mostly **tabular CRUD** with simple FKs: an RDBMS is simpler and cheaper.
- **Heavy aggregation** and reporting over entire datasets: use a warehouse.
- **Very high write throughput** that needs horizontal write scaling (IoT telemetry, logs): use time-series or wide-column stores.
- **Large blobs** or documents with no relationships.
- The team cannot operate another database, **and** the graph queries are rare: a recursive CTE is "good enough".

## 9. Java and Spring Boot implementation: polyglot persistence

```
Order service ──(JPA)──► PostgreSQL (system of record)
        │ outbox / CDC
        ▼
      Kafka ──► Graph sync (Neo4jClient UNWIND/MERGE) ──► Neo4j (connected read model)
                                                           ▲
Recommendation / Fraud services ──(SDN, Neo4jClient)───────┘
```

Each service uses the Spring Data module for its store. The graph is fed by events, not by dual writes. See [ADR-006](../architecture/architecture-decision-records.md).

## 10. Best practices and common mistakes

- ✓ Introduce Neo4j for a **specific, high-value query family**. Measure against the current solution.
- ✓ Keep the system of record where transactions and reporting live.
- ✗ Moving everything into Neo4j "because the graph is flexible".
- ✗ Comparing on simple lookups (all databases are fast at `WHERE id = ?`).
- ✗ Benchmarking with tiny datasets. The difference appears with depth and size.

## 11. When should a Solution Architect use it?

Use the checklist in [15](15-enterprise-architecture-patterns.md#decision-checklist). Write an ADR, prototype the top 3 queries on realistic data in both stores, and compare latency, complexity of the query code, and operational cost.

## 12. Interview questions

1. Why does a 5-hop query slow down in PostgreSQL but not in Neo4j? Explain at the storage level.
2. Give a use case where MongoDB is a better fit than Neo4j, and explain why.
3. How would you combine PostgreSQL and Neo4j without dual writes?
4. What are Neo4j's scaling limits compared with MongoDB?
5. When is a recursive CTE good enough?
