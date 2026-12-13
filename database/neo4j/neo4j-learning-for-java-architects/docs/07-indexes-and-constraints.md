# 07: Indexes and Constraints

## 1. What is it?

- **Indexes** let the planner find **starting nodes or relationships** by property value without scanning.
- **Constraints** enforce data rules (uniqueness, existence, type, key). Most of them create a backing index.

## 2. Why do we need it?

Every traversal starts somewhere. Without an index, `MATCH (c:Customer {id:$id})` scans all Customer nodes. With the uniqueness constraint it is a single index seek. Constraints are also what make `MERGE` safe under concurrency.

## 3. How does it work internally?

- **Range indexes** are B+trees over property values, per label (or relationship type) and property set.
- **Text indexes** are trigram-based, for `CONTAINS` / `ENDS WITH`.
- **Full-text indexes** use Apache Lucene (analysers, scoring, fuzzy matching), and are queried through procedures.
- **Point indexes** are spatial. **Vector indexes** (5.13+) do approximate nearest-neighbour search (HNSW).
- **Token lookup indexes** (two exist by default) map labels to nodes and relationship types to relationships. Do not drop them.
- Indexes are updated **within the writing transaction**, so they are always consistent. A new index is populated in the background (`state: POPULATING`, then `ONLINE`). Use `CALL db.awaitIndexes()` in scripts.

## 4. Important concepts

### Index types and the predicates they serve

| Type | DDL | Serves |
|---|---|---|
| Range | `CREATE INDEX n FOR (c:Customer) ON (c.city)` | `=`, `IN`, `<`, `>`, `STARTS WITH`, `IS NOT NULL`, ORDER BY |
| Composite | `... ON (c.city, c.tier)` | Equality on all keys (plus a range on the last) |
| Relationship | `FOR ()-[r:CONTAINS]-() ON (r.quantity)` | Predicates on relationship properties |
| Text | `CREATE TEXT INDEX ... ON (c.name)` | `CONTAINS`, `ENDS WITH` |
| Full-text | `CREATE FULLTEXT INDEX ... FOR (p:Product) ON EACH [p.name]` | `db.index.fulltext.queryNodes('idx', 'graph~ OR arch*')` |
| Point | `CREATE POINT INDEX ... ON (s.location)` | `point.distance()`, `point.withinBBox()` |
| Vector | `CREATE VECTOR INDEX ... OPTIONS {indexConfig: {...}}` | `db.index.vector.queryNodes(...)` |

### Constraints and editions

| Constraint | Syntax | Edition |
|---|---|---|
| Uniqueness (node) | `REQUIRE c.email IS UNIQUE` | Community + Enterprise |
| Uniqueness (relationship, 5.7+) | `FOR ()-[r:R]-() REQUIRE r.id IS UNIQUE` | Community + Enterprise |
| Property existence | `REQUIRE c.email IS NOT NULL` | **Enterprise** |
| Node / relationship key | `REQUIRE (c.tenant, c.id) IS NODE KEY` | **Enterprise** |
| Property type (5.9+) | `REQUIRE c.age IS :: INTEGER` | **Enterprise** |

On Community, enforce existence and type rules in the application (Bean Validation on DTOs).

### Composite index usage

A composite index `(city, tier)` is used for `city = 'Paris' AND tier = 'GOLD'`. It is **not** used for `tier = 'GOLD'` alone. In 5.x it can also serve `city = 'Paris'` alone with a filter. Order the keys from most to least commonly filtered.

## 5. Architecture explanation

```mermaid
graph LR
    Q["MATCH (c:Customer {email:$e})-[:PLACED]->(o)"] --> S{Index on<br/>Customer.email?}
    S -- yes --> SEEK[NodeUniqueIndexSeek<br/>1 lookup]
    S -- no --> SCAN[NodeByLabelScan + Filter<br/>every Customer]
    SEEK & SCAN --> EXP[Expand PLACED]
```

## 6. Real-world use cases

- Business keys: unique `customer.id`, `product.sku`.
- Search boxes: full-text over names and descriptions.
- Geo: stores near a point (point index).
- GraphRAG: vector index over document chunk embeddings, then graph expansion.

## 7. Comparison with RDBMS

Similar to SQL B-tree indexes, with one key difference: **you do not index foreign keys**, because relationships are already direct pointers. Indexes are for *entry points*, not for joins.

## 8. Java and Spring Boot implementation

`SchemaInitializer` (idempotent, at startup):

```java
static final List<String> STATEMENTS = List.of(
    "CREATE CONSTRAINT customer_id IF NOT EXISTS FOR (c:Customer) REQUIRE c.id IS UNIQUE",
    "CREATE CONSTRAINT customer_email IF NOT EXISTS FOR (c:Customer) REQUIRE c.email IS UNIQUE",
    ...
    "CREATE FULLTEXT INDEX product_search IF NOT EXISTS FOR (p:Product) ON EACH [p.name]");
```

A violation surfaces as a `DataIntegrityViolationException`, which `GlobalExceptionHandler` maps to **409** (verified with the duplicate email `alice@example.com`).

## 9. Best practices

- One uniqueness constraint per label on its business key.
- Create indexes for every property you **anchor** on, and only those (each index costs write throughput and memory).
- Name your indexes and constraints. Use `IF NOT EXISTS`.
- After bulk loads, wait for `ONLINE` before running queries that depend on them.
- Check usage with `SHOW INDEXES YIELD name, lastRead, readCount`.

## 10. Common mistakes

- Indexing everything "just in case".
- Using functions on indexed properties (`toLower(c.email) = $e`), which disables the index. Store a normalised copy instead.
- Expecting `CONTAINS` to use a range index (it needs a text index).
- Forgetting that the full-text index is queried through a procedure, not through `WHERE`.

## 11. When should a Solution Architect use it?

Make "constraints first" part of the definition of done. Add an index review to every new query in code review, using `PROFILE` on production-like data.

## 12. Interview questions

1. Why don't you index relationships for joins in Neo4j?
2. Which constraints are Enterprise-only, and how do you compensate on Community?
3. When is a composite index used, and when is it not?
4. Range vs text vs full-text index: which one for `CONTAINS 'abc'`?
5. Why is `MERGE` unsafe without a uniqueness constraint?
