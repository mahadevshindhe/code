# Graph vs Relational: an Architecture Comparison

The same CRM domain, modeled both ways, with the operational consequences for an architect.

## Same domain, two schemas

**Relational (PostgreSQL)**

```sql
CREATE TABLE customer   (id text PRIMARY KEY, name text, email text UNIQUE, address_id text REFERENCES address);
CREATE TABLE friendship (customer_a text REFERENCES customer, customer_b text REFERENCES customer,
                         PRIMARY KEY (customer_a, customer_b));
CREATE TABLE orders     (id text PRIMARY KEY, customer_id text REFERENCES customer, ordered_at timestamptz);
CREATE TABLE order_line (order_id text REFERENCES orders, product_id text REFERENCES product, quantity int,
                         PRIMARY KEY (order_id, product_id));
CREATE TABLE product    (id text PRIMARY KEY, sku text UNIQUE, name text, price numeric, category_id text REFERENCES category);
```

**Graph (Neo4j)**

```
(:Customer)-[:LIVES_AT]->(:Address)
(:Customer)-[:FRIEND_OF]->(:Customer)
(:Customer)-[:PLACED]->(:Order)-[:CONTAINS {quantity}]->(:Product)-[:BELONGS_TO]->(:Category)
```

## Same question, two queries: "friends up to 3 hops away"

**SQL (recursive CTE)**

```sql
WITH RECURSIVE network(id, depth, path) AS (
  SELECT CASE WHEN f.customer_a = 'c1' THEN f.customer_b ELSE f.customer_a END, 1,
         ARRAY['c1', CASE WHEN f.customer_a = 'c1' THEN f.customer_b ELSE f.customer_a END]
  FROM friendship f WHERE 'c1' IN (f.customer_a, f.customer_b)
  UNION ALL
  SELECT CASE WHEN f.customer_a = n.id THEN f.customer_b ELSE f.customer_a END, n.depth + 1,
         n.path || CASE WHEN f.customer_a = n.id THEN f.customer_b ELSE f.customer_a END
  FROM network n JOIN friendship f ON n.id IN (f.customer_a, f.customer_b)
  WHERE n.depth < 3
    AND NOT (CASE WHEN f.customer_a = n.id THEN f.customer_b ELSE f.customer_a END) = ANY(n.path)
)
SELECT c.id, c.name, min(depth) FROM network n JOIN customer c ON c.id = n.id
WHERE c.id <> 'c1' GROUP BY c.id, c.name ORDER BY 3, 2;
```

**Cypher**

```cypher
MATCH (c:Customer {id: 'c1'})
MATCH path = (c)-[:FRIEND_OF*1..3]-(other:Customer)
WHERE other <> c
RETURN other.id, other.name, min(length(path)) AS distance ORDER BY distance, other.name
```

## Why the performance differs

| Aspect | RDBMS | Neo4j |
|---|---|---|
| How a hop is resolved | B-tree index lookup on the join column: O(log n) **per hop per row** | Follow a stored pointer from the node's relationship chain: O(1) per hop (index-free adjacency) |
| Cost driver | Size of the joined **tables** | Size of the **visited subgraph** |
| Deep / variable-depth queries | Recursive CTEs; the planner struggles; intermediate results explode | Native variable-length expansion with uniqueness and bounds |
| Aggregations over whole tables | Excellent (columnar extensions, parallel scans) | Adequate; not its strength |

The rule: **graphs win when the query follows relationships of unknown or variable depth from a small starting set. Relational wins on set-oriented scans and aggregations over many rows.**

## Architecture consequences

| Concern | Relational | Graph (Neo4j) |
|---|---|---|
| Schema evolution | Migrations (DDL), schema-first | Schema-optional: new labels, properties and relationship types without DDL. Constraints still recommended |
| Integrity | FKs, CHECK, NOT NULL, rich constraints | Uniqueness, existence (Enterprise), node key (Enterprise), property type (Enterprise 5.9+). No FKs needed, because relationships cannot dangle |
| Transactions | ACID, configurable isolation | ACID, read committed |
| Horizontal write scaling | Sharding via Citus, Vitess, etc. | Single writer per database (Raft leader); Enterprise has composite databases for federation |
| Read scaling | Replicas | Secondaries / followers (Enterprise) |
| Ecosystem and skills | Huge, ubiquitous | Smaller; Cypher is now standardised as ISO GQL |
| Reporting / BI | Native | Usually export to a warehouse |
| ORM | JPA/Hibernate | Spring Data Neo4j (OGM-like), Neo4jClient |

## Polyglot persistence: the common enterprise pattern

```mermaid
graph LR
    APP[Order service] -- "system of record" --> PG[(PostgreSQL)]
    PG -- "CDC (Debezium)" --> K[(Kafka)]
    K -- "Neo4j Kafka connector / consumer" --> N[(Neo4j<br/>connected read model)]
    REC[Recommendation & fraud services] --> N
    BI[BI / reporting] --> DW[(Warehouse)]
    K --> DW
```

Keep transactional truth where it already lives. Project the **relationships** into Neo4j for the queries that need them. This is CQRS with a graph read model; see ADR-006 in [architecture-decision-records.md](architecture-decision-records.md).
