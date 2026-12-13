# 02: Neo4j Architecture

## 1. What is it?

Neo4j is a native graph database written in Java. **Native** means its storage engine and query engine are both built around graphs: relationships are stored as records with direct pointers, not emulated on top of tables or documents.

## 2. Why do we need to understand it?

As an architect you size memory, pick an edition, plan HA and diagnose slow queries. All of that depends on knowing where data lives (page cache vs disk), how queries are planned (cost-based, cached plans), and how transactions are made durable (the write-ahead transaction log).

## 3. How does it work internally?

```mermaid
graph TB
    CL[Clients: Java driver, Browser, cypher-shell] -- "Bolt :7687 / HTTP :7474" --> CON[Connectors]
    CON --> SEC[Authentication / authorization]
    SEC --> TXM[Transaction manager<br/>locks, deadlock detection]
    TXM --> CYPHER
    subgraph CYPHER [Cypher engine]
      PARSE[Parse] --> PLAN[Cost-based planner] --> CACHE[Plan cache] --> RUNTIME[Runtime]
    end
    RUNTIME --> KERNEL[Kernel]
    KERNEL --> PC[Page cache - off-heap]
    KERNEL --> IDX[Indexes]
    PC --> STORE[Store files]
    TXM --> TXLOG[Transaction log - WAL]
```

### Storage engine overview

Neo4j 5 Community uses the **aligned record format**. Enterprise defaults to the newer **block format**, which co-locates a node with its properties and relationships for fewer I/Os.

| Store | Holds | Size (aligned) |
|---|---|---|
| Node store | in-use flag, pointer to first relationship, first property, labels | fixed |
| Relationship store | start/end node, type, pointers to prev/next relationship of **both** nodes, first property | fixed |
| Property store | key/value blocks; long strings and arrays in dynamic stores | fixed + dynamic |
| Label / relationship-type token stores | name dictionaries | small |
| Schema store / index files | constraints and indexes | varies |

Because records are fixed-size, record *N* is at offset `N × recordSize`. Following a pointer costs O(1). The per-node relationship chains (grouped by type and direction for dense nodes, more than 50 relationships by default) are what make traversal independent of the total graph size.

### Page cache

An **off-heap** cache of store-file pages (8 KB). If your store fits in the page cache, traversals never touch disk. It is sized with `server.memory.pagecache.size`. This is the single most important performance setting.

### Heap

The JVM heap holds transaction state, query execution state and plan caches. It is sized with `server.memory.heap.initial_size` / `max_size`. Large transactions (millions of updates in one transaction) consume heap, which is why batching (`CALL IN TRANSACTIONS`) matters.

### Transactions and durability

1. A transaction builds its changes in memory and takes **write locks** on the entities it modifies.
2. On commit, the changes are appended to the **transaction log** (a write-ahead log) and fsynced. Once that completes, the commit is durable.
3. Store files are updated in the page cache, and flushed at **checkpoints**.
4. After a crash, recovery replays the transaction log from the last checkpoint.

In a cluster, the transaction log entries are what Raft replicates.

### Query execution

1. **Parse and analyse** Cypher into an abstract syntax tree.
2. **Plan:** the cost-based planner uses **statistics** (label counts, relationship counts per type, index selectivity) to choose anchors, join order and operators.
3. **Cache:** plans are cached by **query text**. That is why parameters (`$id`) matter: one plan for all values.
4. **Execute:** with the *slotted* runtime (Community) or the *pipelined* / *parallel* runtime (Enterprise), streaming rows lazily to the client.

`EXPLAIN` shows the plan without running the query. `PROFILE` runs it and reports rows and db hits per operator ([10](10-performance-and-optimization.md), [Lab 11](../labs/lab-11-indexing-and-performance/README.md)).

### Bolt protocol and drivers

Bolt is a binary, versioned, connection-oriented protocol. The official Java driver keeps a **connection pool**, supports **routing** (`neo4j://` scheme: fetch a routing table, send writes to the leader and reads to followers), and offers **transaction functions** with automatic retries on transient errors.

| URI scheme | Meaning |
|---|---|
| `bolt://host:7687` | Direct connection to one server |
| `neo4j://host:7687` | Routing (works for a single server too; required for clusters) |
| `+s` / `+ssc` suffix | TLS with a CA-verified / self-signed certificate |

### Databases

A **DBMS** hosts several **databases**: `system` (users, roles, metadata) plus user databases. Community supports **one** user database (`neo4j`). Enterprise supports many, plus composite databases (federated queries across databases).

## 4. Important concepts

- Native graph storage, index-free adjacency
- Page cache vs heap
- Transaction log (WAL), checkpoints, recovery
- Cost-based planner, plan cache, parameters
- Bolt, routing driver, connection pool
- `system` vs user databases

## 5. Architecture explanation in our setup

The Docker container runs one Neo4j 5.26 Community instance with 1 GB heap and 512 MB page cache (`docker-compose.yml`), its store in the volume `neo4j-data`, and the transaction logs in `/data/transactions`. The Spring Boot app connects with `bolt://localhost:7687` through one `Driver`, which holds a pool of up to 50 connections (`application.yml`).

## 6. Real-world enterprise considerations

- Size the page cache to the store size (`du -sh /data/databases/neo4j`) plus growth.
- Separate disks for the transaction logs and the store when I/O-bound.
- Use the routing scheme `neo4j://` from day one, so moving to a cluster is a configuration change.

## 7. Comparison with RDBMS

| | PostgreSQL / MySQL | Neo4j |
|---|---|---|
| Storage unit | Heap/clustered pages of rows | Fixed-size node/relationship/property records |
| Relationship lookup | B-tree index on FK, per row | Pointer chain on the node |
| Cache | shared_buffers / buffer pool | Page cache (off-heap) |
| WAL | WAL / redo log | Transaction log |
| Planner | Cost-based | Cost-based |
| Protocol | PG wire / MySQL protocol | Bolt |

## 8. Java and Spring Boot implementation

```yaml
spring:
  neo4j:
    uri: bolt://localhost:7687          # neo4j:// for clusters
    authentication: { username: neo4j, password: ${NEO4J_PASSWORD} }
    pool:
      max-connection-pool-size: 50
      connection-acquisition-timeout: 30s
```

Boot creates one `org.neo4j.driver.Driver`. Customise anything the properties do not cover with a `ConfigBuilderCustomizer` bean.

## 9. Best practices

- Give the page cache enough RAM before anything else.
- Always parameterise queries.
- Keep transactions small. Batch big writes.
- Prefer the `neo4j://` routing scheme.

## 10. Common mistakes

- Giving all the RAM to the heap: GC pauses, and a page cache too small to hold the graph.
- Building a `Driver` per request. It is heavyweight; use a singleton.
- String-concatenated queries, which defeat the plan cache and open the door to injection.

## 11. When should a Solution Architect care?

Whenever you size infrastructure, choose an edition or cloud tier, define HA/DR, or troubleshoot latency.

## 12. Interview questions

1. What does the page cache hold, and how do you size it?
2. Describe the write path of a Neo4j transaction until it is durable.
3. Why do parameters improve performance?
4. `bolt://` vs `neo4j://`: what is the difference?
5. Why are fixed-size records important for traversal speed?
