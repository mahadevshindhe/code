# SQL vs NoSQL

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

"NoSQL" is not one thing. It covers four families, and each one trades some relational property for scale, latency or a better fit to one access pattern.

| Family | Examples | Data model | Query power | Sweet spot |
|---|---|---|---|---|
| **Relational** | PostgreSQL, MySQL, Oracle, SQL Server | Normalized tables, foreign keys, joins | Full SQL: ad-hoc joins, aggregates, constraints | Business data with relationships and invariants |
| **Key-value** | Redis, DynamoDB (simple use), etcd | Opaque value by key | Get / put by key | Sessions, caches, counters, config |
| **Document** | MongoDB, Couchbase, Firestore | Self-contained JSON documents | Rich queries within a document, secondary indexes, limited joins | Aggregates read and written as a unit: orders, profiles, catalogs |
| **Wide-column** | Cassandra, ScyllaDB, HBase, Bigtable | Partition key → sorted rows (clustering key) | By partition key (+ clustering range) only | Huge write rates, time series, per-user timelines |
| **Graph** | Neo4j, Neptune | Nodes and edges | Traversals (Cypher, Gremlin) | Many-hop relationships: fraud rings, recommendations |

The real axes behind the labels:

- **Schema-on-write vs schema-on-read.** SQL rejects bad data at insert time. Document stores accept anything, so the schema moves into application code and lives in every reader.
- **Normalize vs denormalize.** SQL stores each fact once and joins at read time. NoSQL usually copies data into the shape of the read, so reads are one lookup and updates touch every copy.
- **Query-first vs data-first design.** In SQL you model the data and write any query later. In Cassandra/DynamoDB you list the queries first and build one table (or index) per query.
- **Transactions and consistency.** Relational databases give multi-row ACID transactions. Most NoSQL stores give atomicity per item/document/partition, often with tunable consistency. (MongoDB 4+, DynamoDB transactions and the NewSQL systems narrow this gap.)
- **Scale-out model.** NoSQL systems were designed to shard by key from day one. Relational databases scale up first and shard with effort (see [Sharding](../sharding-and-partitioning)), or you choose a distributed SQL system (CockroachDB, YugabyteDB, Spanner, Aurora DSQL).

## 2. Why It Matters for an Architect

- **The database outlives the code.** Migrating 5 TB from MongoDB to PostgreSQL is a project; choosing wrong is expensive.
- **The default should be a relational database.** PostgreSQL handles JSON (`jsonb` with GIN indexes), full-text search, key-value and time series well enough for most systems. Choose NoSQL for a stated reason: a write rate or data size one node can't take, a latency SLO at a scale where joins hurt, or a data shape (graph) SQL handles badly.
- **Access patterns decide the model.** A document store is excellent when every read is "give me this whole aggregate" and painful when reports need to slice across aggregates.
- **Denormalization is a product decision.** An order *should* keep the product name and price it was bought at. A user's display name in 10 million comments probably should not be copied.
- **Operational cost differs:** a managed PostgreSQL is a known quantity; a self-run Cassandra ring needs repair, compaction tuning and capacity planning.

## 3. Scenario: The Designed-For Query

[`SqlVsNoSqlDemo`](src/main/java/com/sysdesign/sqlnosql/SqlVsNoSqlDemo.java) loads the same 20,000 orders (1,000 customers, 50 products, 1–3 lines each) into three models and asks for one customer's orders with product names.

| Model | What it reads |
|---|---|
| [`RelationalStore`](src/main/java/com/sysdesign/sqlnosql/RelationalStore.java) | The order rows, the line rows and one joined product row per line |
| [`DocumentStore`](src/main/java/com/sysdesign/sqlnosql/DocumentStore.java) | One document per order: lines and product names are embedded |
| [`WideColumnStore`](src/main/java/com/sysdesign/sqlnosql/WideColumnStore.java) | One partition (the customer), already sorted newest first by the clustering key |

The document and wide-column models win this query because the data was stored in the shape of the answer. With indexes and a buffer pool the join is still fast; the difference grows with network hops (sharded data) and with rows per aggregate.

## 4. Scenario: Changing a Shared Fact

Rename product 3:

- **Relational:** one `UPDATE`, one row. Every later join sees the new name.
- **Document:** the name was copied into every order that contains it. With no index on `lines.productId` that is a full collection scan, and roughly 4% of documents are rewritten. Each rewrite is atomic per document, but the whole rename is not: readers see a mix of old and new names until it finishes.
- **Wide-column:** the summaries were written as derived text. Fixing them means rebuilding the table from the source of truth.

The lesson is not "documents are bad". It is: **copy only data that is immutable from the reader's point of view** (a price at purchase time) or that you are willing to update asynchronously (with a backfill job and a tolerance for temporary mismatch).

## 5. Scenario: The Query Nobody Planned

Six months later product management wants revenue per product and "every order containing product-5".

- **Relational:** `SELECT p.name, SUM(p.price * l.qty) FROM order_line l JOIN product p ... GROUP BY p.name`. It's a scan, but it is one statement, no schema change, and an index makes it fast.
- **Wide-column:** the only key is `customer_id`. The query reads every partition on every node (`ALLOW FILTERING`). The real fix is a second table (`orders_by_product`) written alongside the first, plus a backfill.
- **Document:** add a secondary index on `lines.productId`; cross-document aggregates go through the aggregation pipeline, or more often an export to a warehouse.

This is the hidden cost of query-first modeling: **new questions need new tables.** Systems that do it well (DynamoDB single-table design, Cassandra) pair it with CDC into an analytics store (see [Polyglot Persistence](../polyglot-persistence)).

## 6. Trade-offs

| Decision | Relational | NoSQL |
|---|---|---|
| Schema | Enforced by the database; migrations needed ([Flyway](../schema-migrations-flyway)) | Flexible; every reader must handle every version ever written |
| Reads | Joins assemble any shape | One lookup when stored in the read's shape; other shapes are expensive |
| Writes | Each fact once; constraints checked | Fast blind writes (LSM, see [Indexing](../indexing)); copies to keep in sync |
| Transactions | Multi-row ACID | Usually per item/document/partition |
| Scale-out | Read replicas easy; write sharding hard | Built-in partitioning by key |
| Ad-hoc queries | Excellent | Poor to impossible without a new index or table |
| Ecosystem | JPA, jOOQ, every BI tool | Product-specific drivers and query languages |

## 7. Anti-patterns

- **"We chose MongoDB because the schema might change."** It will change either way; SQL with migrations makes the change explicit and checked.
- **Relational modeling in a document store**: one collection per table, `$lookup` everywhere. You get the costs of both and the benefits of neither.
- **Wide-column without an access-pattern list**, then `ALLOW FILTERING` in production.
- **Unbounded arrays in a document** (all comments inside the post): documents have size limits (16 MB in MongoDB) and every update rewrites the document.
- **Copying mutable shared data everywhere** without a plan for updating the copies.
- **Using a NoSQL store for money** without understanding its transaction scope.

## 8. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Relational | Spring Data JPA (Hibernate), Spring Data JDBC, jOOQ, plain `JdbcClient` |
| JSON in SQL | PostgreSQL `jsonb` + Hibernate 6+ `@JdbcTypeCode(SqlTypes.JSON)` |
| Document | Spring Data MongoDB (`MongoTemplate`, `@Document`, repositories) |
| Wide-column | DataStax Java driver, Spring Data Cassandra; ScyllaDB drivers |
| Key-value | Spring Data Redis, AWS SDK v2 DynamoDB Enhanced Client |
| Graph | Spring Data Neo4j |
| Testing against the real thing | Testcontainers modules for every store above |

## 9. Design Checklist

- [ ] Access patterns listed with expected QPS, latency target and result size
- [ ] Data size and growth over 3 years estimated (does one primary fit?)
- [ ] Consistency and transaction scope each operation needs
- [ ] For every copied field: is it immutable, or how are copies updated?
- [ ] Plan for ad-hoc and analytical queries (replica, warehouse, CDC)
- [ ] Team skills and the managed-service offering considered
- [ ] Defaulted to PostgreSQL unless a stated requirement rules it out

## 10. Code Examples

| Class | Scenario |
|---|---|
| [`Model`](src/main/java/com/sysdesign/sqlnosql/Model.java) | Customers, products, orders and lines |
| [`RelationalStore`](src/main/java/com/sysdesign/sqlnosql/RelationalStore.java) | Normalized tables, index lookups, joins, an ad-hoc aggregate |
| [`DocumentStore`](src/main/java/com/sysdesign/sqlnosql/DocumentStore.java) | Embedded aggregate, secondary index, the cost of renaming a copied field |
| [`WideColumnStore`](src/main/java/com/sysdesign/sqlnosql/WideColumnStore.java) | Partition key + clustering order; a query off the key scans everything |
| [`SqlVsNoSqlDemo`](src/main/java/com/sysdesign/sqlnosql/SqlVsNoSqlDemo.java) | Loads all three and prints rows/documents/partitions read per scenario |

### Run it

From `05-databases/`:

```bash
mvn test -pl sql-vs-nosql
java -cp sql-vs-nosql/target/classes com.sysdesign.sqlnosql.SqlVsNoSqlDemo
```

---

## 11. Interview Questions

1. **When would you choose NoSQL over a relational database?**
   When a stated requirement rules out a relational primary: a write rate or data size beyond one node with no natural sharding story, single-digit-millisecond latency at very large scale on simple key access, a data shape like graphs, or a schemaless ingest pipeline. "Flexibility" alone is not a reason.

2. **What does "model for your queries" mean in Cassandra or DynamoDB?**
   Choose the partition key so each query hits one partition, and the clustering/sort key so the result is already ordered. One table (or GSI) per access pattern, with denormalized copies kept in sync by the writer.

3. **What do you lose when you denormalize?**
   Single-place updates and the guarantee that copies agree. You get update anomalies, more storage and write amplification in exchange for cheaper reads.

4. **Does MongoDB support transactions?**
   Single-document operations have always been atomic. Multi-document ACID transactions exist since 4.0 (replica sets) and 4.2 (sharded), at a performance cost; good schemas rarely need them.

5. **How does PostgreSQL compete with document stores?**
   `jsonb` columns with GIN indexes, JSON path queries, and generated columns let you keep schemaless parts next to relational ones, with full ACID.

6. **What is NewSQL?**
   Distributed SQL databases (Spanner, CockroachDB, YugabyteDB, TiDB) that shard and replicate automatically with consensus while keeping SQL and serializable transactions. They cost more write latency (consensus round trips) than a single primary.

7. **What is the "schema on read" risk?**
   Old documents with old shapes live forever. Every reader must handle all of them, or you run background migrations; there's no `ALTER TABLE` to force it.

8. **How do you run analytics on a NoSQL operational store?**
   Stream changes (CDC, DynamoDB Streams, MongoDB change streams) into a warehouse or lakehouse and query there.

---

## 12. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 2 (Data Models and Query Languages)
- Pramod Sadalage, Martin Fowler, *NoSQL Distilled*
- Alex DeBrie, *The DynamoDB Book* (single-table design)
- DataStax, *Data modeling in Apache Cassandra* (query-first design)
- MongoDB docs, *Data Modeling Introduction* and *Embedded vs Referenced* patterns
- PostgreSQL docs, *JSON Types* and *GIN Indexes*
