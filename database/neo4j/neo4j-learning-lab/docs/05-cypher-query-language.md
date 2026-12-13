# 05: Cypher Query Language

## 1. What is it?

**Cypher** is Neo4j's declarative graph query language. You describe **patterns** in ASCII art, `(node)-[:REL]->(node)`, and Neo4j finds them. Cypher is the main input to **ISO/IEC 39075 GQL** (2024), the first new ISO database language since SQL, and Neo4j 5 is progressively GQL-conformant.

## 2. Why do we need it?

Patterns read like the whiteboard drawing, and variable-length paths, shortest paths and subgraph patterns are first-class. Expressing the same in SQL takes recursive CTEs and self-joins.

## 3. How does it work internally?

The query text is parsed, then planned by the cost-based planner (using statistics and indexes), then the plan is cached by text and executed lazily, streaming rows. See [02](02-neo4j-architecture.md) and [10](10-performance-and-optimization.md).

## 4. Important concepts: the clause reference

Every example below runs against the seed data (`scripts/02-seed-data.cypher`). The outputs are verified, and the labs contain these exact statements.

**Sample data** (for the whole page):

```
Customers: c1 Alice (London), c2 Bob (London), c3 Carol (Paris), c4 Dave (Berlin), c5 Eve (Paris), c6 Frank (Madrid)
FRIEND_OF: Alice-Bob, Alice-Carol, Bob-Dave, Carol-Dave, Dave-Eve, Eve-Frank
Orders:    o1 Alice[Laptop, Graph Databases], o2 Bob[Laptop, Headphones], o3 Carol[Graph Databases, Clean Architecture x2],
           o4 Dave[Headphones, Running Shoes], o5 Eve[Running Shoes, Yoga Mat], o6 Bob[Graph Databases, Clean Architecture]
```

### CREATE

```cypher
CREATE (c:Customer {id: 'c9', name: 'Ivy', email: 'ivy@example.com', version: 0})-[:LIVES_AT]->(:Address {id: 'addr-c9', city: 'Oslo'})
RETURN c.name
```

- **Syntax:** a pattern in which every element is created.
- **Execution:** creates 2 nodes and 1 relationship, and sets their properties and labels, in one transaction.
- **Output:** `"Ivy"`.
- **Real world:** event or fact insertion where duplicates are impossible or acceptable.

### MATCH + WHERE + RETURN

```cypher
MATCH (c:Customer)-[:LIVES_AT]->(a:Address)
WHERE a.city = 'London'
RETURN c.name AS name ORDER BY name
```

Output: `Alice`, `Bob`. Execution: a label scan (or an index seek if `Address.city` is indexed), then an expand along `LIVES_AT`, then a filter.

### MERGE

```cypher
MERGE (cat:Category {name: 'Garden'})
ON CREATE SET cat.createdAt = datetime()
ON MATCH  SET cat.lastSeen = datetime()
RETURN cat.name
```

Match the full pattern, or create it. Idempotent, so it is the backbone of ingestion. Pair it with a uniqueness constraint ([04](04-nodes-and-relationships.md)).

### SET / REMOVE

```cypher
MATCH (c:Customer {id: 'c1'}) SET c.tier = 'GOLD', c:Vip RETURN labels(c), c.tier
// ["Customer","Vip"], "GOLD"
```

### DELETE / DETACH DELETE

```cypher
MATCH (:Customer {id:'c1'})-[r:FRIEND_OF]-(:Customer {id:'c6'}) DELETE r       // relationship only
MATCH (c:Customer {id: 'c9'}) DETACH DELETE c                                  // node + its relationships
```

`DELETE` on a node that still has relationships fails: `Cannot delete node<..>, because it still has relationships`.

### WITH

```cypher
MATCH (c:Customer)-[:PLACED]->(:Order)-[l:CONTAINS]->(p:Product)
WITH c, sum(l.quantity * p.price) AS spent
WHERE spent > 200
RETURN c.name, spent ORDER BY spent DESC
```

Output: `Bob 1435.0, Alice 1245.0, Dave 240.0`. `WITH` is a pipeline stage that projects and aggregates. This one is GROUP BY + HAVING.

### OPTIONAL MATCH

```cypher
MATCH (c:Customer) OPTIONAL MATCH (c)-[:PLACED]->(o:Order)
RETURN c.name, count(o) AS orders ORDER BY orders DESC, c.name
```

Output: `Bob 2, Alice 1, Carol 1, Dave 1, Eve 1, Frank 0`. Like a LEFT OUTER JOIN: missing parts become `null`.

### UNWIND

```cypher
UNWIND $rows AS row
MERGE (p:Product {id: row.id}) SET p.name = row.name, p.price = row.price
```

Turns a list into rows. **This is the standard batch-write pattern from Java**: one statement, thousands of rows, one round trip.

### ORDER BY, SKIP, LIMIT

```cypher
MATCH (p:Product) RETURN p.name, p.price ORDER BY p.price DESC SKIP 1 LIMIT 2
// Headphones 150.0, Running Shoes 90.0
```

### Aggregations

`count`, `sum`, `avg`, `min`, `max`, `collect`, `percentileCont`, `stDev`. Grouping is **implicit**: every non-aggregated expression in `RETURN`/`WITH` is a grouping key.

```cypher
MATCH (p:Product)-[:BELONGS_TO]->(c:Category)
RETURN c.name AS category, count(p) AS products, collect(p.name) AS names ORDER BY category
// Books 2 [...], Electronics 2 [...], Sports 2 [...]
```

### Variable-length relationships

```cypher
MATCH path = (:Customer {id: 'c1'})-[:FRIEND_OF*1..3]-(other:Customer)
RETURN other.name, min(length(path)) AS distance ORDER BY distance, other.name
// Bob 1, Carol 1, Dave 2, Eve 3
```

`*1..3` means 1 to 3 hops. **Always set an upper bound.** Neo4j 5 also has **quantified path patterns**: `(a)-[:FRIEND_OF]-{1,3}(b)`.

### Shortest path

```cypher
MATCH p = shortestPath((:Customer {id:'c1'})-[:FRIEND_OF*..10]-(:Customer {id:'c6'}))
RETURN [n IN nodes(p) | n.name] AS route
// ["Alice","Bob","Dave","Eve","Frank"]

MATCH p = SHORTEST 1 (:Customer {id:'c1'})-[:FRIEND_OF]-{1,10}(:Customer {id:'c6'})   // Neo4j 5 / GQL syntax
RETURN [n IN nodes(p) | n.name]
```

`allShortestPaths` returns every path of minimal length (Alice to Dave: via Bob **and** via Carol).

### Subqueries

```cypher
// EXISTS: filter by a pattern
MATCH (c:Customer) WHERE EXISTS { (c)-[:PLACED]->(:Order)-[:CONTAINS]->(:Product)-[:BELONGS_TO]->(:Category {name:'Books'}) }
RETURN c.name                                                    // Alice, Bob, Carol

// COUNT: count a pattern per row
MATCH (c:Customer) RETURN c.name, COUNT { (c)-[:FRIEND_OF]-() } AS friends   // Dave 3, ...

// CALL: correlated subquery, top-N per group (Neo4j 5.23+ scope syntax)
MATCH (cat:Category)
CALL (cat) {
  MATCH (cat)<-[:BELONGS_TO]-(p:Product)<-[l:CONTAINS]-(:Order)
  RETURN p.name AS top, sum(l.quantity) AS units ORDER BY units DESC, top LIMIT 1
}
RETURN cat.name, top, units          // Books Clean Architecture 3 | Electronics Headphones 2 | Sports Running Shoes 2
```

### Index and constraint creation

```cypher
CREATE CONSTRAINT customer_email IF NOT EXISTS FOR (c:Customer) REQUIRE c.email IS UNIQUE;
CREATE INDEX customer_name IF NOT EXISTS FOR (c:Customer) ON (c.name);
CREATE FULLTEXT INDEX product_search IF NOT EXISTS FOR (p:Product) ON EACH [p.name];
SHOW INDEXES; SHOW CONSTRAINTS;
```

See [07](07-indexes-and-constraints.md).

### EXPLAIN and PROFILE

```cypher
EXPLAIN MATCH (c:Customer {id:'c1'})-[:FRIEND_OF*1..3]-(o) RETURN count(o)   // plan only, nothing runs
PROFILE MATCH (c:Customer {id:'c1'})-[:FRIEND_OF*1..3]-(o) RETURN count(o)   // runs; rows + db hits per operator
```

Measured in Lab 11: a filter on 20 000 customers costs **45 019 db hits** without an index and **1 667** with a composite index.

### Other useful constructs

- Map projection: `RETURN c {.id, .name, city: a.city}`
- Pattern comprehension: `[(c)-[:PLACED]->(o) | o.id]`
- List comprehension: `[x IN list WHERE x > 1 | x * 2]`
- `CASE WHEN ... THEN ... ELSE ... END`
- `UNION` / `UNION ALL`
- `CALL { ... } IN TRANSACTIONS OF n ROWS` for batched writes ([09](09-transactions-and-consistency.md))
- `LOAD CSV WITH HEADERS FROM 'file:///x.csv' AS row` ([Lab 11](../labs/lab-11-indexing-and-performance/README.md))

## 5. Architecture explanation: how a query executes

```mermaid
graph LR
    A["MATCH (c:Customer {id:$id})"] -->|NodeUniqueIndexSeek| B["-[:FRIEND_OF*1..3]-"]
    B -->|VarLengthExpand| C["(other)"]
    C -->|Filter other <> c| D["min(length(path))"]
    D -->|EagerAggregation| E[ProduceResults]
```

## 6. Real-world use cases

All use-case query files (`use-cases/*/queries.cypher`) are Cypher showcases: cycle detection (fraud), authorization paths (IAM), blast radius (dependencies), BOM explosion with `reduce` (supply chain).

## 7. Comparison with SQL

| SQL | Cypher |
|---|---|
| `SELECT ... FROM a JOIN b ON ...` | `MATCH (a)-[:R]->(b)` |
| `WHERE` | `WHERE` |
| `GROUP BY` | implicit |
| `HAVING` | `WITH ... WHERE` |
| `LEFT JOIN` | `OPTIONAL MATCH` |
| `WITH RECURSIVE` | `-[:R*1..n]->`, `SHORTEST` |
| `INSERT ... ON CONFLICT` | `MERGE` |
| `UNNEST` | `UNWIND` |

## 8. Java and Spring Boot implementation

```java
// Parameterised, mapped to a record, inside the current Spring transaction
neo4jClient.query("MATCH (c:Customer {id: $id})-[:FRIEND_OF]-(f) RETURN f.name AS name ORDER BY name")
        .bind("c1").to("id")
        .fetchAs(String.class).mappedBy((t, r) -> r.get("name").asString())
        .all();   // [Bob, Carol]
```

## 9. Best practices

- Always use `$parameters`.
- Anchor on indexed properties, put labels on every node pattern, bound every variable-length pattern.
- Reduce cardinality early with `WITH`, and aggregate before further expansion.
- Return only what you need (map projections).

## 10. Common mistakes

- Cartesian products from comma-separated, disconnected patterns (the planner warns: `CartesianProduct`).
- Two `OPTIONAL MATCH`es that multiply rows.
- **Relationship uniqueness within one pattern:** a relationship can be traversed only once per `MATCH` pattern, which can silently drop matches. See the real bug in [Lab 09](../labs/lab-09-custom-cypher-queries/README.md#the-relationship-uniqueness-trap-a-real-bug-found-while-building-this-repo).
- `MERGE` on patterns with unbound nodes.

## 11. When should a Solution Architect care?

Review the Cypher in pull requests like SQL: injection, unbounded paths, missing anchors, missing indexes. Make `PROFILE` output part of the performance review for critical queries.

## 12. Interview questions

1. How does `MERGE` differ from `CREATE`, and when can `MERGE` still produce duplicates?
2. Why might `MATCH (a)-[:R]->(b)<-[:R]-(c)` never return `a = c`?
3. How do you do "top N per group" in Cypher?
4. `EXPLAIN` vs `PROFILE`?
5. Why must variable-length bounds be literals, and how do you handle user-provided depths safely?
