# Lab 06: Relationships and Traversal

**Goal:** traverse relationships in both directions, run variable-length paths and shortest paths, and expose them through the API.
**Time:** 60 minutes. **Prerequisite:** seed data loaded.

## The social graph

```
  Alice ─── Bob ─── Dave ─── Eve ─── Frank
    └────── Carol ───┘
```

## Run the Cypher

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-06-relationships-and-traversal/traversal.cypher
```

## Expected results (verified)

| # | Query | Result |
|---|---|---|
| 1 | Dave's friends: outgoing, incoming, either | `[Eve]`, `[Bob, Carol]`, `[Bob, Carol, Eve]` (list order may vary) |
| 2 | Alice's friends of friends | `Dave` |
| 3 | Network up to 3 hops | `Bob 1, Carol 1, Dave 2, Eve 3` |
| 4 | Shortest path Alice to Frank | `[Alice, Bob, Dave, Eve, Frank]`, 4 hops |
| 5 | All shortest paths Alice to Dave | `[Alice, Bob, Dave]`, `[Alice, Carol, Dave]` |
| 7 | Common friends of Alice and Dave | `Bob, Carol` |
| 8 | What Alice's friends bought | `Clean Architecture 2, Graph Databases 2, Headphones 1, Laptop 1` |

## How traversal executes

`MATCH (c:Customer {id:'c1'})-[:FRIEND_OF*1..3]-(other)`:

1. **Anchor:** a `NodeUniqueIndexSeek` on the `customer_id` constraint finds Alice in O(log n).
2. **Expand:** follow Alice's FRIEND_OF relationship chain, which is stored with the node, so there is no index lookup per hop.
3. **Repeat** up to depth 3. Within one path a relationship is never reused, so the traversal cannot loop forever.

The cost grows with the **number of relationships touched**, not with the total size of the database. That is the core performance argument for graphs ([docs/01](../../docs/01-graph-database-fundamentals.md)). The risk: with an average degree *d*, depth *k* touches about *d^k* paths. Always set an upper bound, and keep depth parameters validated (`CustomerGraphService.MAX_DEPTH`).

## The same traversals over REST

Start the app (Lab 04), then:

```powershell
Invoke-RestMethod "http://localhost:8080/api/customers/c1/friends"
Invoke-RestMethod "http://localhost:8080/api/customers/c1/network?depth=2"
Invoke-RestMethod "http://localhost:8080/api/customers/c1/common-friends?otherId=c4"
Invoke-RestMethod -Method Put "http://localhost:8080/api/customers/c1/friends/c6"   # idempotent MERGE
```

Expected `network?depth=2`:

```json
[ {"id":"c2","name":"Bob","distance":1}, {"id":"c3","name":"Carol","distance":1}, {"id":"c4","name":"Dave","distance":2} ]
```

Implementation: `CustomerGraphService.network()`. The depth bound cannot be a Cypher parameter (`*1..$depth` is not allowed), so the service validates it as an int in 1..4 and formats it into the query. Never format user *strings* into Cypher: that is Cypher injection.

## Exercises

1. Write a query for the people Alice can reach in **exactly** 3 hops but not fewer.
2. Using `shortestPath`, find the "degree of separation" between every pair of customers.

<details><summary>Solutions</summary>

```cypher
// 1
MATCH (a:Customer {id:'c1'}), (o:Customer) WHERE o <> a
MATCH p = shortestPath((a)-[:FRIEND_OF*..10]-(o))
WITH o, length(p) AS d WHERE d = 3 RETURN o.name;
// 2
MATCH (a:Customer), (b:Customer) WHERE a.id < b.id
MATCH p = shortestPath((a)-[:FRIEND_OF*..10]-(b))
RETURN a.name, b.name, length(p) AS degrees ORDER BY degrees DESC;
```
</details>

## Checkpoint

- [ ] You can explain directed storage vs undirected querying
- [ ] You know why unbounded `*` is dangerous
