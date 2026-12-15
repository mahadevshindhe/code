# Sharding and Partitioning

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

**Partitioning** splits one data set into pieces. **Sharding** puts those pieces on different machines so that storage and write throughput scale past one node. (Replication copies the *same* data; sharding splits *different* data. Real systems do both: every shard is itself replicated.)

- **Vertical partitioning:** split by columns or tables (move `user_photos` to its own database). Simple, limited.
- **Horizontal partitioning / sharding:** split by rows using a **shard key**.
- **Single-node partitioning** (PostgreSQL `PARTITION BY RANGE`, MySQL partitions) keeps all pieces on one server. It helps with data lifecycle (drop last year's partition) and partition pruning, not with throughput.

### Strategies

| Strategy | Mapping | Pros | Cons | Used by |
|---|---|---|---|---|
| **Hash mod N** | `hash(key) % N` | Even spread, no metadata | Changing N moves ~all data | Naive app-level sharding |
| **Fixed slots / virtual shards** | `hash(key) % S` → slot → node table | Adding a node moves 1/(N+1); key→slot never changes | Pick S up front (much larger than node count) | Redis Cluster, Elasticsearch, Couchbase, Vitess, Citus |
| **Consistent hashing** | Ring of virtual nodes | Same movement property, no slot table | Uneven without many vnodes | Cassandra, DynamoDB, Riak ([module 03](../../03-load-balancing-and-proxies/consistent-hashing)) |
| **Range** | Sorted key ranges per shard; split when large | Efficient range scans; splits adapt to data | Hot spot on sequential keys | HBase, Bigtable, CockroachDB, TiDB, MongoDB ranged |
| **Directory / lookup** | A service maps key → shard | Full control, move tenants individually | The directory is a dependency and must be cached | Multi-tenant SaaS (tenant → cell) |
| **Geo / entity-based** | By region or tenant | Data residency, isolation | Uneven tenants | Cell-based architectures |

## 2. Why It Matters for an Architect

- **Sharding is a one-way door.** It adds routing, cross-shard queries, distributed transactions and operational complexity. Exhaust the cheaper options first: bigger instance, read replicas, caching, archiving cold data, partitioning on one node. A single modern PostgreSQL primary can handle tens of thousands of writes per second and many terabytes.
- **The shard key decides everything.** Queries that include it hit one shard; queries without it fan out to all. Cross-shard transactions need 2PC or sagas. Pick the key that matches the dominant access pattern and the transaction boundary (usually the tenant, user or account).
- **Rebalancing must be planned from day one:** with hash-mod-N, adding capacity is a full data migration.
- **Skew kills sharding:** one big tenant or one celebrity key can saturate a shard while the others idle.

## 3. Scenario: Adding a Shard

[`ShardingDemo`](src/main/java/com/sysdesign/sharding/ShardingDemo.java) goes from 4 to 5 shards over 100,000 keys:

- [`HashModPartitioner`](src/main/java/com/sysdesign/sharding/HashModPartitioner.java): about **80%** of keys change shard (a key stays only when `h % 4 == h % 5`). Adding capacity means moving almost all the data while serving traffic.
- [`SlotPartitioner`](src/main/java/com/sysdesign/sharding/SlotPartitioner.java) with 1,024 slots: the new node takes 204 slots from the others, about **20%** of keys, the minimum possible. The key→slot function never changes; only the small slot→node table does, and a slot moves as a unit (copy, catch up, flip the table entry).

Choose the slot count large enough for your maximum future node count (Redis uses 16,384). An Elasticsearch index's primary shard count is fixed at creation; changing it means a reindex or `_split`.

## 4. Scenario: Sequential Keys and Hot Spots

The last 10,000 inserts with time-ordered ids (auto-increment, timestamps, UUIDv7):

- [`RangePartitioner`](src/main/java/com/sysdesign/sharding/RangePartitioner.java): **all of them** go to the last shard. The other shards serve only old data. Range-partitioned systems handle this by splitting hot ranges automatically, pre-splitting, or by not using a monotonically increasing key as the leading part of the shard key.
- `HashModPartitioner`: spread evenly. The cost is the next scenario.

## 5. Scenario: Range Queries

`WHERE id BETWEEN 40000 AND 40999`:

- Range partitioning: one shard ([`shardsFor`](src/main/java/com/sysdesign/sharding/RangePartitioner.java)).
- Hash partitioning: all 4 shards (scatter-gather), because neighbouring keys are scattered on purpose.

A common compromise is a **compound key**: hash the first part, range the second. Cassandra's `PRIMARY KEY ((user_id), created_at)` and DynamoDB's partition + sort key do this: users spread evenly, and each user's timeline is a range scan on one partition.

## 6. Scenario: A Hot Key

One key receives 30% of all writes (a celebrity's like counter, a flash-sale product) on 8 shards:

- Unsalted: one shard takes the 30% plus its normal share, more than 3× the mean load. Adding shards does not help.
- **Salted** ×8: writes go to `key#0` ... `key#7` on different shards. Reads must fan out to the 8 sub-keys and combine them (see the sharded counters idea). Apply salting only to known-hot keys, because it makes every read of them more expensive.

Other answers: cache the hot reads, buffer and batch the writes, or give the hot tenant its own shard (directory-based routing).

## 7. Scenario: Routing Queries

[`ShardedOrders`](src/main/java/com/sysdesign/sharding/ShardedOrders.java) shards 50,000 orders by `customer_id` over 8 shards:

| Query | Shards contacted |
|---|---|
| A customer's orders (shard key in predicate) | 1 |
| An order by `order_id`, scatter-gather | 8 |
| An order by `order_id`, global secondary index | 2 (index partition + data shard) |
| Total revenue | 8 (every aggregate fans out; each shard returns a partial sum) |

- **Local secondary index:** each shard indexes its own rows. Writes stay local; reads by the indexed column fan out. (Cassandra secondary indexes, MongoDB, Elasticsearch.)
- **Global secondary index:** the index is itself partitioned by the indexed column. Reads hit one index partition; every write updates a second shard, so the index is usually asynchronous and eventually consistent (DynamoDB GSIs).
- **Embed the shard in the id:** Instagram-style ids carry the shard number (`id = timestamp | shard | sequence`), so an order id alone routes to its shard with no index.

Scatter-gather latency is the **slowest** shard's latency: the p99 of a fan-out to 8 shards is close to the p99.9 of one shard.

## 8. Cross-Shard Operations

- **Transactions:** keep transactional boundaries inside one shard by choosing the shard key well. Otherwise use two-phase commit (supported by Vitess, Citus, CockroachDB, Spanner at a latency cost) or sagas ([module 07](../../07-distributed-systems)).
- **Joins:** co-locate related tables on the same shard key (Citus "distributed tables" with the same distribution column), replicate small reference tables to every shard, or denormalize.
- **Unique constraints across shards:** only on the shard key, or via a separate uniqueness table/service.
- **Ids:** auto-increment per shard collides; use Snowflake-style ids, UUIDv7, or per-shard ranges.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| When to shard | Late: simple until it hurts, painful migration | Early: complexity paid before it's needed |
| Placement | Hash: even load, no range scans | Range: range scans, hot spots on sequential keys |
| Rebalancing | Fixed slots: move units, small metadata | Consistent hashing: no table, needs vnodes for balance |
| Secondary index | Local: cheap writes, fan-out reads | Global: one-shard reads, extra write + eventual consistency |
| Where routing lives | App/library (ShardingSphere-JDBC): no hop, every service must know | Proxy (Vitess, Citus coordinator, ShardingSphere-Proxy): transparent, one more hop |

## 10. Anti-patterns

- **Sharding before measuring** whether a bigger node, replicas or caching would do.
- **`hash % N` with no plan for changing N.**
- **A shard key that most queries don't include:** everything becomes scatter-gather.
- **A low-cardinality shard key** (country, status): few huge shards that can't be split further.
- **A monotonically increasing shard key under range partitioning.**
- **Cross-shard transactions on the hot path.**
- **Ignoring skew:** one enterprise tenant can be 1,000× the median tenant.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| App-level routing | Spring `AbstractRoutingDataSource` keyed by tenant/shard; Hibernate multi-tenancy (`MultiTenantConnectionProvider`, `CurrentTenantIdentifierResolver`) |
| Sharding middleware | Apache ShardingSphere (JDBC driver or proxy): sharding rules, distributed key generation, read/write splitting |
| Sharded SQL databases | Vitess (MySQL), Citus (PostgreSQL), CockroachDB, YugabyteDB, TiDB, Spanner |
| Native partitioning | PostgreSQL declarative partitioning (+ `pg_partman`), MySQL `PARTITION BY` |
| NoSQL | Cassandra/Scylla partition keys, DynamoDB partition + sort keys, MongoDB `sh.shardCollection` (hashed or ranged) |
| Ids | Snowflake-style generators, UUIDv7 ([module 07](../../07-distributed-systems)) |

## 12. Design Checklist

- [ ] Shown that one node (plus replicas, cache, archiving) won't be enough, with numbers
- [ ] Shard key chosen from the dominant queries and the transaction boundary
- [ ] Key cardinality high and distribution checked against real data (largest tenant?)
- [ ] Rebalancing approach chosen (slots, consistent hashing, splits) and rehearsed
- [ ] Every cross-shard query and transaction listed, with its strategy
- [ ] Hot-key mitigation for known celebrities or flash events
- [ ] Id generation that works across shards

## 13. Code Examples

| Class | Scenario |
|---|---|
| [`Partitioner`](src/main/java/com/sysdesign/sharding/Partitioner.java) | The routing contract and a 64-bit mixing hash |
| [`HashModPartitioner`](src/main/java/com/sysdesign/sharding/HashModPartitioner.java) | `hash % N` and why resizing moves ~everything |
| [`SlotPartitioner`](src/main/java/com/sysdesign/sharding/SlotPartitioner.java) | Fixed slots, slot table, minimal-movement rebalancing |
| [`RangePartitioner`](src/main/java/com/sysdesign/sharding/RangePartitioner.java) | Range routing, range queries, sequential-key hot spot |
| [`ShardedOrders`](src/main/java/com/sysdesign/sharding/ShardedOrders.java) | Shard-key queries, scatter-gather, global secondary index, fan-out aggregates |
| [`ShardingDemo`](src/main/java/com/sysdesign/sharding/ShardingDemo.java) | Runs all five scenarios, including hot-key salting |

### Run it

From `05-databases/`:

```bash
mvn test -pl sharding-and-partitioning
java -cp sharding-and-partitioning/target/classes com.sysdesign.sharding.ShardingDemo
```

---

## 14. Interview Questions

1. **How do you choose a shard key?**
   High cardinality, even distribution, present in the most frequent queries, and aligned with the transaction boundary (tenant, user, account). Check skew against real data.

2. **Why is `hash % N` a problem?**
   Changing N remaps about N/(N+1) of keys, so adding a shard is a full migration. Use fixed slots or consistent hashing.

3. **Range vs hash partitioning?**
   Range keeps neighbours together: efficient range scans, but sequential keys create a hot shard. Hash spreads load evenly but turns range queries into scatter-gather.

4. **How do you handle a hot key?**
   Cache reads, salt writes across sub-keys and aggregate on read, batch writes, or isolate the key or tenant on dedicated capacity.

5. **How do you query by something other than the shard key?**
   Scatter-gather with local indexes, a global secondary index (extra write, usually async), or encode the shard in the identifier.

6. **How do you do transactions across shards?**
   Avoid them with the shard key choice; otherwise 2PC (consistent, slow, blocking on coordinator failure) or sagas with compensation (eventually consistent).

7. **What is resharding and how do you do it online?**
   Moving data to a new layout: dual-write or log-based copy (CDC) to the new shard, backfill, verify, switch reads, switch writes, clean up. Slot-based systems move one slot at a time.

8. **Partitioning vs sharding vs replication?**
   Partitioning splits data; sharding places partitions on different nodes; replication copies each partition for availability and read scale.

9. **When would you not shard?**
   When the data and write rate fit one primary with headroom, when replicas, caching and archiving cover the read load, or when a managed distributed SQL database can absorb the scale instead.

---

## 15. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 6 (Partitioning)
- Redis docs, *Redis Cluster specification* (hash slots)
- Vitess docs, *Sharding* and *Resharding*; Citus docs, *Choosing a Distribution Column*
- Instagram Engineering, *Sharding & IDs at Instagram* (2012)
- Amazon DynamoDB docs, *Best practices for designing and using partition keys effectively*
- Apache ShardingSphere docs, *Sharding*
