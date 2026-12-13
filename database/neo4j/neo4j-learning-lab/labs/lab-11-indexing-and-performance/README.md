# Lab 11: Indexing and Performance

**Goal:** read execution plans, choose index types, and measure the difference with PROFILE. Also: bulk-load CSV.
**Time:** 90 minutes. **Prerequisite:** seed data loaded. **Reference:** [docs/07](../../docs/07-indexes-and-constraints.md), [docs/10](../../docs/10-performance-and-optimization.md).

## Run

The script generates 20 000 customers, profiles a query before and after indexing, imports `import/customers.csv`, and cleans up.

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-11-indexing-and-performance/indexing-and-performance.cypher
```

For the graphical plan, paste the `PROFILE` statements into Neo4j Browser one at a time. Statements with `CALL { } IN TRANSACTIONS` need the `:auto` prefix in Browser.

## Measured results (Neo4j 5.26 Community, Docker Desktop, verified)

| Query: `city = 'Paris' AND tier = 'GOLD'` | Plan | DB hits | Rows |
|---|---|---|---|
| No index | `NodeByLabelScan` + `Filter` | **45 019** | 1666 |
| Composite index `(city, tier)` | `NodeIndexSeek` | **1 667** | 1666 |

27x fewer storage operations. The gain grows with the dataset size.

## Index types in Neo4j 5

| Index | Supports | Example |
|---|---|---|
| **Range** (default) | `=`, `<`, `>`, `STARTS WITH`, `IS NOT NULL`, ordering | `CREATE INDEX FOR (c:Customer) ON (c.city)` |
| **Composite** range | Equality on all properties (and a range on the last) | `ON (c.city, c.tier)` |
| **Text** | `CONTAINS`, `ENDS WITH` on strings | `CREATE TEXT INDEX ... ON (c.name)` |
| **Full-text** (Lucene) | Ranked search, fuzzy `~`, wildcards, several labels/properties | `CREATE FULLTEXT INDEX ... ON EACH [c.name, c.email]` |
| **Point** | Spatial distance and bounding box | `CREATE POINT INDEX ... ON (s.location)` |
| **Lookup** (built in) | "All nodes with label X" / "all rels of type Y" | created automatically; do not drop |
| **Vector** (5.13+) | Similarity search over embeddings | `CREATE VECTOR INDEX ...` |
| **Uniqueness constraint** | Creates a backing range index | `REQUIRE c.id IS UNIQUE` |

**Indexes find starting points; relationships do the rest.** You do not index to traverse. You index to *anchor* the traversal.

## Reading a plan

Read the plan bottom-up, from the leaf operators to `ProduceResults`. Watch for:

| Operator | Meaning | Action |
|---|---|---|
| `AllNodesScan` | No label in the pattern | Add a label |
| `NodeByLabelScan` + `Filter` | No usable index | Add an index on the filtered property |
| `CartesianProduct` | Disconnected patterns | Intended? (e.g. `MATCH (a),(b)` for linking two nodes). Otherwise connect the patterns |
| `Eager` | A write/read conflict forces materialising all rows | Split the query, or use `CALL IN TRANSACTIONS` |
| `VarLengthExpand(All)` with huge rows | Path explosion | Lower the bound, filter earlier, use `SHORTEST` |

## Batch import options

| Method | Size | Notes |
|---|---|---|
| `UNWIND $rows` from Java (batches of 1k to 10k) | Up to millions | The best default for applications |
| `LOAD CSV` + `CALL IN TRANSACTIONS` | Millions | Shown in this lab. Files go in `./import` |
| `neo4j-admin database import` | Billions, initial load | Offline, into an empty database; the fastest option |
| APOC `apoc.periodic.iterate` | Any | Needs the APOC plugin (also on Community) |

CSV import result (verified): `Liam 2, Mia 1, Noah 2, Olivia 1, Paul 0` friends.

## Slow query log

`docker-compose.yml` enables `db.logs.query` with a threshold of 500 ms. Read it with:

```powershell
docker compose exec neo4j tail -n 20 /logs/query.log
```

## Exercises

1. `PROFILE MATCH (c:Customer) WHERE c.name CONTAINS '1999' RETURN c` with and without the text index. Compare the db hits.
2. Why does `WHERE toLower(c.city) = 'paris'` not use the `customer_city` index? How would you fix it?

<details><summary>Answer to 2</summary>A function applied to an indexed property hides it from the planner. Store a normalised property (for example `cityLower`) and index that, or normalise on write.</details>

## Checkpoint

- [ ] You can spot `NodeByLabelScan`, `CartesianProduct` and `Eager` in a plan
- [ ] You can pick the right index type for a query
