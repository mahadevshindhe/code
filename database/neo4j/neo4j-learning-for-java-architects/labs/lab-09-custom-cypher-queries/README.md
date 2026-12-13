# Lab 09: Custom Cypher Queries

**Goal:** write `@Query` methods and `Neo4jClient` queries, bind parameters safely, map arbitrary results to records, and avoid a subtle Cypher semantics bug.
**Time:** 60 minutes. **Prerequisite:** Lab 08.

## Two ways to run custom Cypher

### A. `@Query` on a repository (the result is an entity)

```java
@Query("""
        MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)
        OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
        RETURN f, collect(r), collect(a)
        ORDER BY f.name
        """)
List<Customer> findFriends(String id);
```

To get mapped relationships, return the **root node, the relationships, and the related nodes**. With `RETURN f` alone, `address` would be null.

### B. `Neo4jClient` (the result is anything)

```java
return neo4jClient.query(RECOMMENDATION_QUERY)
        .bindAll(Map.of("id", id, "limit", limit))
        .fetchAs(Recommendation.class)
        .mappedBy((types, row) -> new Recommendation(
                row.get("productId").asString(), row.get("name").asString(), row.get("score").asLong()))
        .all();
```

## Parameters: always

- `$id` parameters are sent separately from the query text. This prevents **Cypher injection**, and Neo4j caches **one execution plan** for every value.
- Concatenating values into the string breaks both. The single exception in this project is the variable-length *bound* (`*1..%d`), which Cypher does not accept as a parameter. It is an `int` validated to 1..4.

## Run all custom queries by hand

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-09-custom-cypher-queries/custom-queries.cypher
```

In Neo4j Browser you can keep the `$` parameters:

```
:param id => 'c1'
:param limit => 5
```

## The relationship-uniqueness trap (a real bug found while building this repo)

Within **one** `MATCH` pattern, Cypher never traverses the same relationship twice. This is called relationship isomorphism. The first version of the recommendation query was:

```cypher
MATCH (p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(peer:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
```

Carol bought *Graph Databases* and *Clean Architecture* in the **same** order (o3). Both hops use her single `PLACED` relationship to o3, so the pattern does not match, and her vote silently disappeared. The integration test `CustomerApiIT.recommendationsUseCoPurchases` caught it: the expected score was 2, the actual score 1.

The fix is two `MATCH` clauses. Uniqueness applies only within one clause:

```cypher
MATCH (p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(peer:Customer)
WHERE peer <> c
MATCH (peer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
```

`custom-queries.cypher` contains both versions side by side.

## Expected results (verified)

| Query | Result |
|---|---|
| Recommendations for c1 | `p4 Clean Architecture 2`, `p2 Headphones 1` |
| Buggy single-pattern version | `Clean Architecture 1`, `Headphones 1` |
| Related to p1 (Laptop) | `Graph Databases 1`, `Headphones 1` |
| linkFriends with a missing id | `0`, which the service turns into a 404 |
| Full-text `graph~ OR arch*` | Clean Architecture, Graph Databases |

## Exercise

Add `GET /api/products/search?q=...`, backed by the `product_search` full-text index (`CALL db.index.fulltext.queryNodes('product_search', $q)`). Remember: Lucene syntax inside `$q` is still a parameter, so it is safe.

## Checkpoint

- [ ] You know when to use `@Query` and when to use `Neo4jClient`
- [ ] You can explain relationship uniqueness within a pattern
