# 10: Performance and Optimization

## 1. What is it?

The practices that keep Neo4j query latency low and predictable: memory sizing, indexing, query shape, batching, and connection pooling.

## 2. Why do we need it?

A graph database is fast **for the right query shape on a well-sized instance**. Unbounded traversals, missing anchors, super nodes or an undersized page cache make it slow, and the problems often show only at production volume.

## 3. How does it work internally?

Query cost = (finding anchors) + (expanding relationships) × (rows carried) + (property reads) + (aggregation/sorting). The planner estimates cardinalities from statistics and picks the plan with the lowest estimated cost. Execution reads pages through the **page cache**; a page-cache miss means disk I/O.

## 4. Important concepts

### The measurement loop

1. `EXPLAIN` to check the plan shape without running the query.
2. `PROFILE` to get actual rows and **db hits** per operator. Db hits are abstract storage operations: the main cost metric.
3. Change one thing (an index, the query shape) and PROFILE again.

**Measured example** ([Lab 11](../labs/lab-11-indexing-and-performance/README.md), 20 000 customers):

| Query | Plan | DB hits |
|---|---|---|
| `city='Paris' AND tier='GOLD'`, no index | NodeByLabelScan + Filter | 45 019 |
| same, composite index | NodeIndexSeek | 1 667 |

### Graph traversal optimization

- **Anchor** on the most selective indexed node. Help the planner with `USING INDEX c:Customer(id)` only when it picks wrong.
- **Bound depth:** `*1..3`, never `*`.
- **Filter early:** put `WHERE` on the earliest possible pattern element. Use label predicates on intermediate nodes.
- **Reduce rows before expanding:** `WITH DISTINCT`, aggregate, then traverse further.
- **Prefer `SHORTEST`/`shortestPath`** for reachability questions over enumerating all paths.
- **Avoid super-node expansion:** check `COUNT { (n)--() }` and route around hubs, or model buckets.
- **Directed, typed expansion:** `-[:PLACED]->` touches only that chain on dense nodes.

### Plan operators to watch

`AllNodesScan`, `NodeByLabelScan` + `Filter`, `CartesianProduct`, `Eager`, `VarLengthExpand(All)` with exploding rows, `Sort` on large inputs without an index-backed order.

### Memory

- **Page cache** ≥ store size, if you can afford it. A hit ratio below about 98% under steady load means it is too small.
- **Heap** 4-31 GB, depending on concurrency and transaction size.
- Use `neo4j-admin server memory-recommendation`.

### Connection pool sizing (driver)

- The pool is per `Driver`, per server. `max-connection-pool-size` (default 100) should cover the **concurrent transactions** the app runs, not the HTTP thread count.
- Little's law: connections ≈ throughput (tx/s) × average tx duration (s). At 500 tx/s × 20 ms you need about 10 connections. Add headroom: 20-50.
- `connection-acquisition-timeout` should fail fast (seconds), so a pool exhaustion surfaces as an error, not as hanging threads.
- `max-connection-lifetime` should be below any firewall or load-balancer idle timeout.
- The server side has its own thread pool (`server.bolt.thread_pool_max_size`, default 400). The sum of all app pools must not exceed it.

### Batching writes

| Pattern | Throughput |
|---|---|
| One statement per row, one tx per row | very slow (round trip + fsync per row) |
| One tx, many statements | better, limited by heap |
| `UNWIND $batch` (1k-10k rows) per tx | **best default** |
| `CALL {} IN TRANSACTIONS OF n ROWS` | server-side batching for large scripts |
| `neo4j-admin database import` | initial bulk load, millions of rows/s (offline) |

### Caching

The query plan cache is automatic. Result caching belongs in the application (Redis, Caffeine) for expensive, rarely changing results like recommendations. Invalidate on events.

## 5. Architecture explanation

```mermaid
graph LR
    APP[App threads] -- "acquire (timeout 30s)" --> POOL[Driver pool<br/>max 50]
    POOL -- Bolt --> BT[Server Bolt threads]
    BT --> PC{Page cache hit?}
    PC -- yes --> MEM[Memory speed]
    PC -- no --> DISK[Disk I/O]
```

## 6. Real-world use cases

- Fraud scoring: a 2-hop check under 20 ms needs an indexed identifier anchor, a bounded depth, and the graph in the page cache.
- Recommendations at scale: precompute similarity edges nightly, and serve them with 1-2 hops.

## 7. Comparison with RDBMS

RDBMS performance tuning centres on join strategies and indexes on FKs. In Neo4j you tune **anchors** (indexes) and the **amount of graph visited** (model and bounds). Both share plan reading, parameterisation, memory sizing and batching.

## 8. Java and Spring Boot implementation

```yaml
spring.neo4j.pool:
  max-connection-pool-size: 50
  connection-acquisition-timeout: 30s
  max-connection-lifetime: 1h
  log-leaked-sessions: true          # warns if sessions are not closed
```

- Validate depth parameters (`CustomerGraphService.MAX_DEPTH`).
- Limit results (`@Max(50) int limit`).
- Paging on lists (`PageRequest.of(page, size, Sort.by("name"))`).
- Log slow queries on the server (`db.logs.query.threshold=500ms` in `docker-compose.yml`).

## 9. Best practices

- Performance-test with **production-like degree distributions**, not uniform random data.
- Keep a catalogue of critical queries with their PROFILE baselines. Re-check them after model changes.
- Parameterise everything (plan cache).
- Watch the query log and `SHOW TRANSACTIONS` for long runners. Set `db.transaction.timeout`.

## 10. Common mistakes

- Unbounded variable-length paths.
- `OPTIONAL MATCH` chains that multiply rows.
- Returning whole nodes (all properties) when two fields are needed.
- One huge transaction for an import.
- A pool too small (timeouts under load) or far too large (server overload).

## 11. When should a Solution Architect care?

At design time (model for the critical queries), in capacity planning (RAM equals graph size), and in NFRs (latency SLOs per query, and a timeout policy).

## 12. Interview questions

1. What are db hits, and how do you use PROFILE to optimise a query?
2. How do you size the driver connection pool?
3. Why does page-cache sizing matter more than heap for read performance?
4. How do you handle a super node in a traversal?
5. What is the fastest way to load 500 million relationships initially?
