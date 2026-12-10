# MongoDB — Notes for Solution Architects

> Hands-on companions: every section points to a runnable script in `../examples`.

---

## 1. What MongoDB is (and isn't)

- **Distributed document database**: stores BSON documents (binary JSON, with extra types: `ObjectId`, `Date`, `Decimal128`, `Int32/64`, `Binary`, `Timestamp`).
- **Flexible schema**: collections don't force a shape, and you can add rules with `$jsonSchema` validation.
- **Built-in HA & scale-out**: replica sets (HA) and sharding (horizontal scale).
- **ACID**: always for a single document; across documents, shards and collections through multi-document transactions (4.0+/4.2+).
- **Rich query layer**: ad-hoc queries, secondary indexes, the aggregation framework, full-text, geospatial, time-series and change streams. Atlas adds Search, Vector Search and Stream Processing.

### When MongoDB fits well
| Good fit | Weaker fit |
|---|---|
| Aggregates that are read and written together (orders, profiles, catalogs, CMS) | Many-to-many joins across lots of entities on every read |
| Schema that changes often, or polymorphic data | Heavy ad-hoc BI across many related tables (use a warehouse) |
| High write throughput, time series, IoT, events | Strict relational integrity across many entities (FKs, cascades) |
| Geo-distributed apps, data residency (zone sharding) | Graph-traversal-heavy workloads (consider a graph DB) |
| Real-time features (change streams), AI/RAG (Atlas Vector Search) | |

---

## 2. Core concepts

| RDBMS | MongoDB |
|---|---|
| Database | Database |
| Table | Collection |
| Row | Document (max **16 MB**) |
| Column | Field |
| Index | Index (B-tree, many types) |
| JOIN | Embedding, or `$lookup` |
| FK | Reference (enforced by the app, not the DB) |
| Transaction | Single-doc atomicity, or multi-doc transaction |

- `_id` is required and unique. It defaults to an `ObjectId` (12 bytes: timestamp + random + counter), which sorts roughly by insert time.
- Storage engine: **WiredTiger**. It gives document-level concurrency, compression (snappy/zstd/zlib), MVCC snapshots, checkpoints every 60s and a journal (WAL).
- Nesting limit: 100 levels. Field names: avoid `$` and `.`.

Examples: `01-crud.js`, `02-query-operators.js`, `03-update-operators.js`.

---

## 3. Data modeling (the most important architecture decision)

**Rule: data that is accessed together is stored together.** Model for the application's query patterns, not for normalization.

### Process
1. List the workload: each operation, how often it runs, its latency SLO, and its read/write ratio.
2. Find the entities and relationships, and their **cardinality** (one-to-few, one-to-many, one-to-squillions).
3. Choose embedding or referencing for each relationship.
4. Apply patterns.
5. Choose indexes and the shard key.

### Embed vs reference
| Embed when | Reference when |
|---|---|
| Child is read together with the parent | Child is read on its own |
| One-to-few, bounded size | One-to-many or unbounded (risk of the 16 MB limit) |
| Child belongs to one parent only | Child is shared (many-to-many) |
| You need atomic updates of parent + child | Child changes often while the parent stays the same |

**Anti-patterns**: unbounded arrays, huge documents, too many collections, too many indexes, `$lookup` on every read, case-sensitive regex used as a "search", one big "God" collection with no type discriminator.

### Schema design patterns
| Pattern | Use |
|---|---|
| **Extended reference** | Copy the hot fields (e.g. customer name) into the referring doc to avoid joins |
| **Subset** | Embed the latest N items (reviews) and keep the full history in another collection |
| **Computed** | Keep totals/counters up to date on write so reads don't recompute them |
| **Bucket** | Group time-series rows per entity per time window |
| **Outlier** | Flag rare oversized docs and move their overflow to another collection |
| **Attribute** | Store sparse, similar fields as a `[{k,v}]` array, covered by one index |
| **Polymorphic** | Several shapes in one collection, with a `type` discriminator |
| **Schema versioning** | `schemaVersion` field, migrated lazily or in batches |
| **Tree** | Parent ref, child refs, ancestors array, materialized path |
| **Archive** | Move cold data to cheaper storage (Atlas Online Archive) |
| **Approximation** | Update counters every N events instead of on every write |

Examples: `07-data-modeling-patterns.js`, `06-schema-validation.js`.

---

## 4. Indexing

- Without an index, a query does a **COLLSCAN**. With one, it does an **IXSCAN**. The goal is that `keysExamined ≈ docsExamined ≈ nReturned`.
- **ESR rule** for compound indexes: **E**quality fields first, then **S**ort fields, then **R**ange fields.
- A compound index `{a,b,c}` also serves queries on its prefixes `{a}` and `{a,b}`.
- **Covered query**: every filtered and projected field is in the index and `_id` is excluded, so no documents are fetched.
- Every index costs on writes and needs RAM: keep the **working set (hot data + indexes) in the WiredTiger cache** (default: 50% of (RAM − 1 GB)).

| Type | Notes |
|---|---|
| Single / Compound | Most common; order matters |
| Multikey | Created automatically on array fields; at most one array field per compound index |
| Unique | Also on compound keys; use with a partial filter for "unique if present" |
| Partial | Indexes only docs that match a filter (preferred over sparse) |
| Sparse | Skips docs that don't have the field |
| TTL | Expires docs automatically (sessions, OTPs, logs) |
| Text | One per collection; basic stemming. For real search use **Atlas Search** (Lucene) |
| Wildcard | `path.$**` for unknown or user-defined keys |
| Hashed | Even spread for sharding; equality matches only |
| 2dsphere | GeoJSON on a sphere |
| Hidden | Test the effect of dropping an index without actually dropping it |
| Clustered | Collection stored in `_id` order (5.3+) |
| Vector (Atlas) | ANN search on embeddings for semantic search and RAG |

Tools: `explain("executionStats")`, `$indexStats` (finds unused indexes), profiler, Atlas Performance Advisor.

Examples: `04-indexes.js`, `14-performance.js`.

---

## 5. Aggregation framework

A pipeline of stages: `$match → $project/$addFields → $group → $sort → $limit`, with `$unwind`, `$lookup`, `$facet`,
`$bucket`, `$graphLookup`, `$setWindowFields`, `$unionWith`, `$merge/$out`, `$densify`, `$fill`.

Optimization guidelines:
- Put `$match` and `$sort` **early** so they can use indexes. The optimizer reorders some stages itself.
- Use `$project` early to shrink documents.
- Blocking stages (`$group`, `$sort`) have a 100 MB memory limit. Past that, use `allowDiskUse` (on by default in 6.0+).
- `$lookup` to a sharded collection works (5.1+), but it is expensive. If you need it on every read, embed the data instead.
- Use `$merge` for **incremental materialized views** (CQRS-style read models).

Examples: `05-aggregation.js`.

---

## 6. Replication (high availability)

```
          ┌──────────── writes ────────────┐
 App ──▶  PRIMARY ──oplog──▶ SECONDARY ──▶ SECONDARY
                   (async replication; election on failure, typically < 12s)
```

- Replica set = 1 primary + N secondaries. Use an **odd number of voting members** (3 or 5). Max 50 members, 7 voting.
- **Elections** use a Raft-like protocol. The member with the highest priority and the most up-to-date data wins.
- **Oplog**: a capped collection of idempotent operations. Its *window* (in hours) is how long a secondary can be offline and still catch up. Size it for at least 24–72h.
- Member types: priority 0 (never primary), **hidden** (backups/analytics), **delayed** (protection against human error), **arbiter** (votes but holds no data; avoid it, because it weakens majority writes).
- Retryable writes and reads (on by default in drivers) cover a failover transparently.
- **Multi-region**: e.g. 2+2+1 across 3 regions, so losing any one region keeps a majority. Put the arbiter or tie-breaker in the third region.

Examples: `13-replication-sharding-admin.js`.

---

## 7. Consistency: read/write concerns & read preference

| Setting | Options | Trade-off |
|---|---|---|
| **Write concern** `w` | `1`, `"majority"` (default since 5.0), `<n>`, tag set; `j:true` | Higher = more durable, higher latency. `w:1` writes can be **rolled back** on failover |
| **Read concern** | `local`, `available`, `majority`, `linearizable`, `snapshot` | `majority` = never rolled back; `linearizable` = strongest, primary only |
| **Read preference** | `primary`, `primaryPreferred`, `secondary`, `secondaryPreferred`, `nearest` (+ tags, maxStalenessSeconds) | Secondaries = scale reads and geo-locality, but **stale reads** |

- **Causal consistency** (sessions): read-your-writes and monotonic reads, even when reading from secondaries.
- **Transactions**: snapshot isolation. Keep them short (default limit 60s) and change fewer than ~1000 docs per txn. Retry on `TransientTransactionError` / `UnknownTransactionCommitResult` (the driver's `withTransaction` does this).
- Design so that most business operations touch **one document**. Treat transactions as the exception, not the default.

Examples: `08-transactions-consistency.js`.

---

## 8. Sharding (horizontal scale)

```
 App ─▶ mongos (router, stateless, many) ─▶ shard1 (RS) | shard2 (RS) | shardN (RS)
                     │
                config servers (RS: chunk/metadata map)
```

- Data is split into **chunks** (ranges of the shard key, 128 MB by default in 6.0+). The **balancer** moves chunks to even out the data.
- **Shard key choice** is the most important decision:
  - High **cardinality**, low **frequency**, and **non-monotonic** for writes (a monotonic key such as an ObjectId or timestamp puts all inserts on one "hot" shard).
  - Queries should include the shard key. **Targeted** queries go to one shard. Without it, queries are **scatter-gather** to all shards.
  - **Hashed** key: even writes, but range queries scatter. **Ranged/compound** key (e.g. `{tenantId:1, ts:1}`): targeted and ordered.
- You can change the key: `refineCollectionShardKey` (4.4) and `reshardCollection` (5.0+, online).
- **Zone sharding**: pin key ranges to shards in particular regions (GDPR / data residency, tiered hardware).
- Shard only when needed (data > ~1–2 TB per RS, write throughput beyond one primary, or residency rules). Scale vertically first.
- Unique indexes on sharded collections must include the shard key as a prefix.

---

## 9. Security checklist

- **Authentication**: SCRAM-SHA-256, x.509, LDAP, Kerberos, OIDC (workforce/workload identity). Never run prod with auth off.
- **Authorization**: RBAC with least privilege; custom roles; separate accounts per app/service.
- **Network**: bind to private IPs, VPC peering / PrivateLink, IP access lists, firewall 27017.
- **Encryption**: TLS in transit; encryption at rest (WiredTiger, KMIP / cloud KMS); **CSFLE** and **Queryable Encryption** keep sensitive fields encrypted *in use*, so the server never sees plaintext.
- **Auditing**: Enterprise/Atlas audit log for compliance (PCI, HIPAA, SOC2).
- **Field restriction**: views with `$project`/`$redact`.
- **Injection**: never build queries from raw user objects (e.g. a `{ "$gt": "" }` payload). Validate types at the API boundary.

Examples: `12-security.js`, `11-special-collections.js` (view).

---

## 10. Special capabilities

| Feature | Architectural use |
|---|---|
| **Change streams** | CDC, event-driven microservices, cache invalidation, outbox relay, sync to Kafka/Elastic. Resumable with tokens (bounded by the oplog window) |
| **Time-series collections** | IoT, metrics, observability: automatic bucketing, columnar compression, TTL |
| **Capped collections** | Fixed-size logs/queues, tailable cursors |
| **Views / `$merge` MVs** | Read models, security projections, precomputed reports |
| **GridFS** | Files > 16 MB, split into chunks (prefer object storage + metadata in Mongo) |
| **Atlas Search** | Lucene full-text search, facets, autocomplete, fuzzy matching, without a separate Elastic cluster |
| **Atlas Vector Search** | Embeddings stored next to operational data, for semantic search and RAG |
| **Atlas Stream Processing** | Continuous aggregation over Kafka and change streams |
| **Atlas Data Federation / Online Archive** | Query S3 together with the cluster; tier cold data |

Examples: `09-change-streams.js`, `10-text-geo-search.js`, `11-special-collections.js`.

---

## 11. Performance & capacity planning

- **Sizing**: working set (hot docs + all indexes in use) should fit in RAM. Use NVMe/SSD with good IOPS. Use the XFS filesystem on Linux.
- **Connections**: use the driver connection pool (`maxPoolSize`). Each connection costs about 1 MB on the server. Watch out for serverless functions opening too many connections.
- **Writes**: batch with `insertMany`/`bulkWrite` (unordered for throughput). Avoid hot documents (counters updated by every request); shard counters, or use the approximation pattern.
- **Reads**: projections; keyset pagination instead of deep `skip`; `maxTimeMS`; avoid unanchored or case-insensitive regex (no index use).
- **Diagnostics**: profiler / slow query log (`slowms`), `explain`, `currentOp`, `serverStatus`, `mongostat`/`mongotop`, Atlas Query Profiler and Performance Advisor.
- **Key metrics**: replication lag, oplog window, WiredTiger cache dirty/used %, tickets (concurrency), page faults, queues, connection count, disk latency, scanned/returned ratio.

Examples: `14-performance.js`.

---

## 12. Operations, backup & DR

- **Backup**: `mongodump`/`mongorestore` (small datasets, logical); filesystem/volume snapshots (consistent with the journal); Ops Manager / Atlas continuous backup with **point-in-time restore**.
- **RPO/RTO**:
  - RS failover: RTO of seconds, RPO 0 with `w:majority`.
  - Region loss: a multi-region RS gives automatic failover.
  - Logical corruption or a bad deploy: PITR or a delayed secondary.
- **Upgrades**: rolling (secondaries first, then step down the primary), then set `featureCompatibilityVersion`.
- **Schema migrations**: expand/contract; lazy migration with `schemaVersion`; validation in `warn` mode first.
- **Deployment options**: Atlas (managed, multi-cloud), Enterprise Advanced + Ops Manager (on-prem), Kubernetes Operator, Community (self-managed).
- **Test DR**: run failover drills (`rs.stepDown()`, Atlas "Test Failover"/"Simulate Outage").

---

## 13. Integration patterns

- **Microservices**: database-per-service. Use the change-stream **outbox** pattern for reliable events (write the business doc and an outbox doc in one txn, or embed the event in the doc).
- **CQRS**: write model in normalized collections; read models via `$merge` or change streams.
- **Kafka**: MongoDB Kafka Connector (source = change streams, sink = upserts).
- **Analytics**: Atlas SQL / BI Connector, Data Federation to S3/Parquet, or CDC into a warehouse (Snowflake/BigQuery/Databricks).
- **Caching**: often unnecessary when the working set is in RAM. Otherwise use Redis, invalidated via change streams.
- **Multi-tenancy**:
  - (a) Collection per tenant: few large tenants; watch the collection-count limits.
  - (b) `tenantId` field + compound indexes + shard key prefix: many tenants, most common.
  - (c) Database or cluster per tenant: strong isolation, premium tiers.

---

## 14. Architect's decision checklist

1. What are the top 10 queries/writes, their frequencies and their SLOs? Model the data for them.
2. Can each business transaction be **one document**? If not, does it need a multi-doc txn?
3. Are any arrays or documents unbounded? (16 MB limit, update cost)
4. Does each query have an index that follows ESR? Is any index unused?
5. Does the working set fit in RAM? What is the growth rate over 12–36 months?
6. Write concern and read preference per use case. Are stale reads acceptable?
7. Replica set topology across AZs/regions; oplog window ≥ 24–72h.
8. Sharding needed? Shard key: cardinality, frequency, monotonicity, query targeting.
9. Security: auth, TLS, network isolation, encryption (CSFLE/QE), auditing, least privilege.
10. Backup/PITR, RPO/RTO targets, DR drills, monitoring and alerting.
11. Schema evolution strategy (versioning, validation).
12. Search/vector/analytics needs: Atlas features versus extra systems.

---

## 15. Limits worth remembering

| Limit | Value |
|---|---|
| Document size | 16 MB |
| Nesting depth | 100 |
| Indexes per collection | 64 |
| Compound index fields | 32 |
| Replica set members / voting | 50 / 7 |
| Aggregation stage memory (no disk) | 100 MB |
| Transaction runtime (default) | 60 s (`transactionLifetimeLimitSeconds`) |
| Default chunk size | 128 MB (6.0+) |
| Text indexes per collection | 1 |
