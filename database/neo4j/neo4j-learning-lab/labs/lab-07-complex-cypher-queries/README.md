# Lab 07: Complex Cypher Queries

**Goal:** write reporting and API-shaped queries with `WITH`, `OPTIONAL MATCH`, `UNWIND`, aggregations, `CASE`, comprehensions and subqueries (`EXISTS`, `COUNT`, `CALL`).
**Time:** 90 minutes. **Prerequisite:** seed data loaded. **Reference:** [docs/05](../../docs/05-cypher-query-language.md).

## Run

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-07-complex-cypher-queries/complex-queries.cypher
```

## SQL to Cypher cheat sheet

| SQL | Cypher |
|---|---|
| `GROUP BY` | implicit: non-aggregated columns in `RETURN`/`WITH` are the grouping keys |
| `HAVING` | `WITH ... WHERE` on the aggregate |
| `LEFT OUTER JOIN` | `OPTIONAL MATCH` |
| `json_agg` / `array_agg` | `collect()` |
| unnest / lateral | `UNWIND` |
| correlated subquery | `CALL (x) { ... }`, `EXISTS { }`, `COUNT { }` |
| `CASE WHEN` | `CASE WHEN` (the same) |

## Expected results (verified)

| # | Query | Result |
|---|---|---|
| 1 | Spend above 200 (`WITH` + `WHERE`) | Bob 1435.0, Alice 1245.0, Dave 240.0 |
| 2 | Orders per customer (`OPTIONAL MATCH`) | Bob 2, Alice 1, Carol 1, Dave 1, Eve 1, Frank 0 |
| 3 | `UNWIND` catalogue check | Laptop TRUE, Yoga Mat TRUE, Unknown Gadget FALSE |
| 5 | Segmentation (`CASE`) | Bob/Alice GOLD, Dave/Carol/Eve SILVER, Frank PROSPECT |
| 6 | Nested document (pattern comprehension) | `Bob, London, [{order:o6, items:[...]}, {order:o2, items:[...]}]` |
| 8 | Book buyers (`EXISTS`) | Alice, Bob, Carol |
| 9 | Friend counts (`COUNT {}`) | Dave 3, Alice 2, Bob 2, Carol 2, Eve 2, Frank 1 |
| 10 | Top product per category (`CALL (cat) {}`) | Books: Clean Architecture 3, Electronics: Headphones 2, Sports: Running Shoes 2 |
| 12 | Orders per day (temporal) | 2026-01-11 1, 2026-01-12 1, 2026-01-13 1 |

## Execution notes

- **`WITH` is a pipeline barrier.** Rows are projected (and aggregated) before the next stage. Use it to reduce cardinality early: aggregate, then expand further.
- **Pattern comprehension (query 6)** builds a nested result in one round trip, so the API layer has no N+1 query problem. The map projection `c {.id, .name}` does the same for properties.
- **`CALL (cat) { ... LIMIT 1 }`** runs once per outer row. It is the clean way to do "top-N per group", which in SQL needs window functions. The `CALL (x) {}` syntax requires Neo4j 5.23+. Older versions use `CALL { WITH x ... }`.
- **Cardinality traps:** two independent `OPTIONAL MATCH`es multiply rows (3 orders x 4 friends = 12 rows). Aggregate between them with `WITH`, or use `COUNT {}` / comprehensions.

## Exercises

1. For each category, the customer who spent the most in it.
2. Customers who bought **every** product in the Books category.
3. Return a JSON-like document per product with its category and the names of all buyers.

<details><summary>Solutions</summary>

```cypher
// 1
MATCH (cat:Category)
CALL (cat) {
  MATCH (cat)<-[:BELONGS_TO]-(p)<-[l:CONTAINS]-(:Order)<-[:PLACED]-(c:Customer)
  RETURN c.name AS topCustomer, sum(l.quantity * p.price) AS spent ORDER BY spent DESC LIMIT 1
}
RETURN cat.name, topCustomer, spent;
// 2
MATCH (books:Category {name:'Books'})<-[:BELONGS_TO]-(b:Product)
WITH collect(b) AS allBooks
MATCH (c:Customer)
WHERE all(b IN allBooks WHERE EXISTS { (c)-[:PLACED]->(:Order)-[:CONTAINS]->(b) })
RETURN c.name;          // Bob, Carol
// 3
MATCH (p:Product)
RETURN p {.name, .price, category: [(p)-[:BELONGS_TO]->(c) | c.name][0],
          buyers: [(p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(c) | c.name]} AS product;
```
</details>

## Checkpoint

- [ ] You can rewrite any GROUP BY/HAVING query in Cypher
- [ ] You can build an API response in a single query
