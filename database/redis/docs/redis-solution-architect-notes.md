# Redis — Notes for Solution Architects

What a solution architect needs to decide where Redis fits, how to model data in it, and how to run it in production.
Runnable examples for every topic are in [`../examples`](../examples); see the [README](../README.md).

---

## 1. What Redis is (and isn't)

Redis is an **in-memory data structure server**. Each key holds a typed value (string, hash, list, set, sorted set,
stream, JSON, vector set…), and commands work on that type on the server, atomically.

- **Very fast**: sub-millisecond latency, around 100k+ ops/s per core. Commands run on one main thread, so each command is atomic.
  I/O threads only handle network reads and writes.
- **Memory-first**: the whole dataset lives in RAM. Persistence (RDB/AOF) exists for recovery, not as an on-disk store you query.
- **Data structures, not tables**: there are no joins and no ad-hoc queries over values, unless you add the Query Engine (§8).
- **Redis 8** (open source, AGPLv3 / RSALv2 / SSPLv1) ships JSON, Query Engine (search + vectors), TimeSeries,
  probabilistic types and Vector Sets in the core. Earlier versions needed Redis Stack modules for these.
- **Forks and alternatives**: Valkey (Linux Foundation fork of Redis 7.2, BSD), KeyDB, Dragonfly. Managed services:
  AWS ElastiCache / MemoryDB, Azure Managed Redis, GCP Memorystore, Redis Cloud.

### When Redis fits well
| Use case | Why Redis |
|---|---|
| Cache in front of a DB or API | Sub-ms reads, TTLs, eviction policies |
| Session store | Hash + TTL, fast lookups by token |
| Rate limiting, quotas, counters | Atomic INCR, Lua, TTL |
| Leaderboards, rankings, priority queues | Sorted sets: O(log N) updates and range queries |
| Real-time analytics (uniques, DAU, top-N) | HyperLogLog, bitmaps, Count-Min Sketch, Top-K |
| Job queues, event streaming (small/medium) | Lists (simple), Streams (consumer groups, ack, replay) |
| Pub/Sub fan-out, notifications | PUBLISH/SUBSCRIBE; WebSocket backplane |
| Distributed locks, idempotency keys | SET NX PX with tokens |
| Geo "nearby" queries | GEOSEARCH |
| Semantic search / RAG / LLM semantic cache | Vector Sets or Query Engine vector index |
| Feature store / online ML features | Hashes/JSON, low-latency reads |

### When Redis is the wrong choice
- **System of record for critical data** you cannot afford to lose. Replication is asynchronous and AOF `everysec` can lose
  about 1 s of writes. Use a durable DB and keep Redis as a cache or derived store. (AWS MemoryDB is the exception: it is durable.)
- **Datasets much larger than RAM** at a reasonable cost (RAM costs far more than disk).
- **Complex relational queries, joins, reporting**: use an RDBMS or a warehouse.
- **Long-term event logs and high-volume streaming** with retention measured in days or weeks: use Kafka or Pulsar. Redis Streams sit in RAM.

---

## 2. Data types and their complexity

| Type | Model | Key ops (complexity) | Typical use |
|---|---|---|---|
| String | bytes ≤ 512 MB | GET/SET/INCR O(1) | cache values, counters, flags, locks |
| Hash | field → value map | HGET/HSET O(1), HGETALL O(N) | objects, sessions, carts; per-field TTL (7.4+) |
| List | linked list (quicklist) | push/pop O(1), LINDEX/LRANGE O(N) | queues, stacks, capped feeds |
| Set | unique unordered | SADD/SISMEMBER O(1), SINTER O(N·M) | tags, followers, dedup |
| Sorted set | unique members + score | ZADD/ZRANK O(log N), range O(log N + M) | leaderboards, time indexes, priority queues |
| Bitmap | bits in a string | SETBIT/GETBIT O(1), BITCOUNT O(N) | daily active users, feature flags per user |
| HyperLogLog | ≤ 12 KB sketch | PFADD/PFCOUNT O(1) | unique counts (~0.81% error) |
| Geo | sorted set of geohashes | GEOSEARCH O(N + log M) | nearby stores and drivers |
| Stream | append-only log | XADD O(1), XRANGE O(log N + M) | event sourcing, job processing with acks |
| JSON | JSON document | path get/set ~O(size of path) | nested documents, partial updates |
| TimeSeries | (ts, value) samples | TS.ADD O(1)*, range | metrics, IoT, downsampling |
| Bloom / Cuckoo / CMS / Top-K / t-digest | sketches | O(k) | membership, frequency, percentiles |
| Vector Set | element → vector + attrs | VADD/VSIM ~O(log N) HNSW | similarity search |

**Rule**: any O(N) command on a big key (`KEYS`, `HGETALL`, `SMEMBERS`, `LRANGE 0 -1`, `DEL` of a huge key) blocks
the single thread. Use `SCAN`/`HSCAN`/`SSCAN`/`ZSCAN`, paginate, and delete large keys with `UNLINK` (it frees memory in the background).

**Memory encodings**: small hashes, lists, sets and zsets use compact `listpack`/`intset` encodings, roughly 5–10× smaller.
Many small hashes cost less memory than many top-level string keys. Thresholds such as `hash-max-listpack-entries` are configurable.

---

## 3. Key design

- **Naming**: `object-type:id:field`, e.g. `user:1001`, `user:1001:sessions`, `cache:product:42`. Keep names short but readable.
- **Namespaces / tenancy**: prefix with the tenant (`t42:user:1001`). Do not rely on numbered DBs (`SELECT 1`), because Cluster supports only DB 0.
- **Every cache key gets a TTL.** Add random jitter (±10%) so keys created together don't expire together.
- **Avoid big keys**: aim for values under 100 KB and collections under about 10k elements. Split them, for example by bucketing `followers:{id}:{bucket}`.
- **Avoid hot keys**: one key always lives on one shard. Spread a hot counter across `counter:{n}` shards and sum them, or add a client-side cache.
- **Cluster hash tags**: `{user:1001}:profile` and `{user:1001}:cart` land in the same slot, so multi-key ops,
  transactions and Lua scripts can use both. Use hash tags only where you need them, since they concentrate load.
- **Secondary indexes**: keep them yourself (a sorted set of ids by score, a set per tag) inside MULTI or Lua, or use the Query Engine (§8).

---

## 4. Caching strategies

| Pattern | How | Trade-off |
|---|---|---|
| **Cache-aside (lazy)** | App reads cache → on miss reads DB → `SET key val EX ttl` | Most common. A stale window lasts until TTL or invalidation; the first read after a miss is slow |
| **Read-through** | Cache library loads from DB on a miss | Same as cache-aside, but hidden behind the library |
| **Write-through** | Write DB and cache together | Cache is always fresh; writes are slower; you may cache data nobody reads |
| **Write-behind** | Write cache, flush to DB asynchronously | Fast writes; data loss risk; complex (Redis Data Integration, RDI, can help) |
| **Refresh-ahead** | Refresh hot keys before TTL expires | Avoids misses on hot keys; costs extra work |

**Invalidation**: delete on write (`DEL`), not update, because concurrent update races can leave stale data. For multi-service
setups, use CDC (Debezium → consumer → `DEL`) or keyspace notifications.

**Cache stampede (thundering herd)** when a hot key expires:
- Mutex: the first caller takes `SET lock:key NX PX` and rebuilds; others wait or serve stale data.
- Probabilistic early refresh (XFetch) or soft TTL stored inside the value.
- TTL jitter.

**Other failure modes**: *cache penetration* (requests for keys that don't exist): cache a null or put a Bloom filter
in front. *Cache avalanche* (many keys expire at once, or Redis goes down): jitter, replicas, circuit breaker, and
falling back to the DB with a concurrency limit.

**Eviction (`maxmemory-policy`)**:
- `allkeys-lru` / `allkeys-lfu`: pure cache. LFU suits skewed access patterns.
- `volatile-lru` / `volatile-lfu` / `volatile-ttl`: evict only keys that have a TTL (mixed cache + data).
- `noeviction` (default): writes fail with OOM when memory is full. Use for queues and primary data.
- Set `maxmemory` to about 70–80% of RAM so there is headroom for fork (copy-on-write), buffers and fragmentation.

**Client-side caching**: RESP3 `CLIENT TRACKING` lets the server invalidate keys held in an in-process cache. This gives near-zero-latency
reads for hot keys without serving stale data.

---

## 5. Messaging: Lists vs Pub/Sub vs Streams

| | Lists (`LPUSH`/`BRPOP`/`LMOVE`) | Pub/Sub | Streams |
|---|---|---|---|
| Delivery | one consumer per message | all current subscribers | per group: one consumer; across groups: all |
| Persistence | yes | **no** (offline subscriber = lost) | yes |
| Ack / redelivery | manual (`LMOVE` to a processing list) | no | `XACK`, PEL, `XAUTOCLAIM` |
| Replay / history | no | no | yes, by ID or time |
| Fits | simple job queues | live notifications, cache invalidation fan-out | event sourcing, reliable workers, small audit logs |

Streams scale: cap length with `XADD ... MAXLEN ~ N` or `MINID`. Monitor PEL growth. Pick idempotent consumers,
because delivery is at-least-once. Sharded pub/sub (`SPUBLISH`) scales Pub/Sub across Cluster.
When you need very high throughput, long retention or partitions with ordering: Kafka.

---

## 6. Atomicity: transactions, Lua, Functions

- Every single command is atomic.
- **MULTI/EXEC**: queues commands and runs them together, with no interleaving. There is **no rollback**: a command that
  fails at runtime doesn't undo the others. **WATCH** gives optimistic check-and-set (EXEC returns nil if a watched key changed).
- **Lua (`EVAL`)**: runs read-decide-write logic atomically in one round trip. It is the usual tool for rate limiters, lock
  release and conditional decrements. Keep scripts short, because a script blocks the server while it runs.
- **Functions (`FUNCTION LOAD` / `FCALL`, 7.0+)**: named libraries that persist and replicate with the data. Prefer them
  over ad-hoc EVAL for application logic.
- **Redis 8.4+**: `SET ... IFEQ/IFNE`, `DELEX ... IFEQ` and `DIGEST` give compare-and-set and compare-and-delete without Lua.
- Cluster: all keys in a transaction or script must hash to one slot, so use hash tags.

---

## 7. Distributed locks & coordination

- Single instance: `SET lock:res <unique-token> NX PX 30000`; release with compare-and-delete (Lua or `DELEX IFEQ`).
  Pick a TTL longer than the work, or renew it (watchdog) for long tasks.
- **Redlock** (majority over N independent primaries) is debated: process pauses and clock jumps can break its
  safety. When correctness depends on the lock, also use **fencing tokens** (`INCR` a token, and have the storage reject older tokens),
  or use a consensus system (etcd, ZooKeeper) or DB row locks.
- Rate limiting algorithms: fixed window (`INCR`+`EXPIRE`), sliding log (sorted set), sliding counter, token bucket
  (Lua), GCRA. All are shown in `12-patterns-cache-lock-ratelimit.redis`.
- Idempotency keys: `SET idem:<key> processing NX EX 86400`, then store the result.

---

## 8. Query Engine, JSON, vectors (Redis 8)

- **JSON**: nested documents with JSONPath, atomic partial updates (`JSON.NUMINCRBY`, `ARRAPPEND`, `MERGE`).
- **Query Engine** (`FT.*`): secondary indexes over Hash or JSON keys with a given prefix. Field types: TEXT (full-text,
  stemming, fuzzy, prefix), TAG (exact match), NUMERIC, GEO/GEOSHAPE, VECTOR. Indexes update synchronously on each write.
  `FT.AGGREGATE` handles group-by, reduce and apply.
  - Cost: extra memory for indexes and slower writes. On Cluster, queries fan out to every shard (Redis Software/Cloud
    coordinate this; open-source Cluster needs the coordinator build). Plan index fields deliberately.
- **Vectors**:
  - *Query Engine VECTOR field*: FLAT (exact) or HNSW (approximate), FLOAT32/FLOAT16, COSINE/L2/IP. Combine KNN with metadata filters
    (`(@category:{tech})=>[KNN 5 @embedding $vec]`); hybrid text + vector queries are supported.
  - *Vector Sets* (`VADD`/`VSIM`): a native type with HNSW, quantization (Q8/BIN), JSON attributes and filter expressions. Simplest choice for
    pure similarity search.
  - Uses: RAG retrieval, **semantic cache** for LLM responses (look up by embedding similarity of the prompt), recommendations,
    deduplication.
- **TimeSeries**: retention, compaction rules (downsampling), label-based multi-series queries, duplicate policies.
- **Probabilistic**: Bloom/Cuckoo (membership), Count-Min Sketch (frequency), Top-K (heavy hitters), t-digest
  (percentiles). They use far less memory than exact structures, with a known error rate.

---

## 9. Persistence & durability

| | RDB snapshot | AOF (append-only file) |
|---|---|---|
| How | fork + point-in-time dump (`BGSAVE`, `save` rules) | log of every write, rewritten in the background |
| Data loss on crash | since last snapshot (minutes) | `appendfsync everysec`: ≤ ~1 s; `always`: ~none, but slow |
| Restart speed | fast | slower (replays the log; 7.0+ uses multi-part AOF with an RDB base) |
| Use | backups, DR copies, fast restarts | durability |

- Recommended: **AOF everysec + RDB** for any data you care about. A pure cache can turn both off.
- `fork()` uses copy-on-write. Under heavy writes memory can briefly double, so keep RAM headroom and disable Transparent Huge Pages (THP).
- `WAITAOF numlocal numreplicas timeout` (7.2+) waits until writes are fsynced locally and/or on replicas.
- Backups: copy RDB files off-box on a schedule and test restores.

---

## 10. High availability & scaling

### Replication
- Async primary → replica copy. Replicas serve reads (watch for stale reads) and support failover.
- `WAIT n timeout` makes the client wait for n replica acks. This reduces the chance of losing writes but doesn't make replication synchronous.
- Partial resync uses the replication backlog. Size `repl-backlog-size` so a brief disconnect doesn't trigger a full resync.

### Sentinel (HA without sharding)
- At least 3 Sentinel processes monitor the primary, agree on a quorum, promote a replica and tell clients the new address.
- Clients must be Sentinel-aware. Fits when the data fits on one node.

### Redis Cluster (sharding + HA)
- 16,384 hash slots spread over primaries; each primary has replicas. Failover is built in.
- Clients are cluster-aware and follow `MOVED`/`ASK` redirects. Multi-key ops need keys in one slot (hash tags).
- Minimum production setup: 3 primaries + 3 replicas, spread across availability zones.
- Resharding moves slots online. Only DB 0 is available.
- Scale reads with replicas; scale writes and memory with more shards.

### Topology decision
| Need | Choose |
|---|---|
| Dev / non-critical cache | single instance |
| Data fits on one node and HA is needed | primary + replicas + Sentinel (or a managed Multi-AZ service) |
| Data or throughput exceeds one node | Cluster |
| Multi-region active-active writes | Redis Enterprise/Cloud Active-Active (CRDTs) or app-level replication |
| Durable primary database with the Redis API | AWS MemoryDB (multi-AZ transaction log) |

**Split-brain**: after a partition, an isolated primary can keep taking writes that are lost on failover.
`min-replicas-to-write` and `min-replicas-max-lag` limit this.

---

## 11. Security checklist

- Never expose 6379 to the internet. Use private subnets / VPC, security groups and firewalls.
- **ACL users** (6.0+) with least privilege: limit key patterns (`~cache:*`), channels (`&chan`) and command categories
  (`-@dangerous -@admin`). Disable or password-protect the `default` user.
- **TLS** in transit (`tls-port`), and mTLS where needed. Use encryption at rest on managed services and disks.
- Rename or deny dangerous commands through ACL (`FLUSHALL`, `KEYS`, `CONFIG`, `DEBUG`, `MODULE`).
- Keep `protected-mode yes`; bind to private interfaces.
- Store secrets in a vault and rotate ACL passwords (a user can have several passwords during rotation).
- Audit with `ACL LOG` and managed-service audit logs. Patch regularly, especially Lua-related CVEs.
- Sensitive data: Redis is RAM plus dump files, so encrypt fields in the app when needed and set TTLs on PII.

---

## 12. Performance & capacity planning

- **Memory sizing** = (keys × (avg key + value + ~50–90 B overhead)) × replication factor ÷ fragmentation headroom.
  Measure with `MEMORY USAGE` on sample keys and `INFO memory` (`used_memory`, `mem_fragmentation_ratio`).
- **Latency killers**: O(N) commands on big keys, `KEYS *`, big Lua scripts, fork on large datasets, swapping (never allow
  swap), network round trips (use **pipelining** or `MGET`/`MSET`), and too many connections (use pooling).
- Turn on I/O threads (`io-threads`) for network-heavy loads on large instances.
- Tools: `SLOWLOG`, `LATENCY DOCTOR`, `redis-cli --bigkeys / --memkeys / --hotkeys / --latency`, `redis-benchmark`,
  `INFO commandstats`.
- Connection count: each client buffer uses memory. Set `maxclients` and client output buffer limits (pub/sub, replica).

---

## 13. Observability & operations

Metrics to alert on:
- `used_memory` vs `maxmemory`, `evicted_keys`, `mem_fragmentation_ratio`
- `instantaneous_ops_per_sec`, latency percentiles, `blocked_clients`, `connected_clients`, `rejected_connections`
- Cache `keyspace_hits / (hits + misses)` (hit ratio), `expired_keys`
- Replication: `master_link_status`, `master_repl_offset` lag, `connected_slaves`
- Persistence: `rdb_last_bgsave_status`, `aof_last_write_status`, fork time (`latest_fork_usec`)

Tooling: Prometheus `redis_exporter` + Grafana, RedisInsight, and cloud provider dashboards.
Runbooks: failover drill, restore from backup, resize/reshard, cluster node replacement, big-key cleanup.

---

## 14. Integration patterns

- **Spring Boot**: `spring-boot-starter-data-redis` (Lettuce), `@Cacheable` with `RedisCacheManager`, Spring Session,
  `RedisTemplate`/`StringRedisTemplate`, and Redis OM Spring for JSON and search.
- **Clients**: Lettuce / Jedis / Redisson (Java), redis-py, node-redis / ioredis, go-redis, StackExchange.Redis.
- **CDC → cache**: Debezium/Kafka keeps Redis in sync with the system of record. Redis Data Integration (RDI) does the same as a managed product.
- **Microservices**: shared cache with per-service key prefixes, a distributed rate limiter at the API gateway (Spring Cloud
  Gateway and Kong support Redis), saga/outbox helpers with Streams, and a WebSocket backplane over Pub/Sub.
- **AI apps**: vector store for RAG, LLM semantic cache, agent memory, conversation history (lists or streams with TTL).

---

## 15. Architect's decision checklist

1. **Role**: cache, ephemeral state, or primary data? This decides persistence, eviction policy and HA.
2. **Data loss tolerance (RPO)** and **recovery time (RTO)** → AOF/RDB, replicas, Multi-AZ, backups.
3. **Access patterns first**: which reads and writes, at what rate? Pick the data type per pattern.
4. **Size**: dataset now and in 2 years, value sizes, key count → memory sizing, single node or Cluster.
5. **Consistency needs**: stale cache window, invalidation strategy, read-from-replica staleness.
6. **Atomicity needs**: single command, MULTI, Lua/Functions; cluster slot planning (hash tags).
7. **TTL and eviction** for every key family.
8. **Security**: network isolation, ACL per service, TLS, secrets.
9. **Managed or self-hosted**, licensing (Redis 8 AGPL/RSAL/SSPL vs Valkey BSD), and cost (RAM is the main cost).
10. **Failure modes**: what happens when Redis is slow or down? Timeouts, circuit breaker, falling back to the DB without a stampede.
11. **Observability**: metrics, alerts, slow log, big-key checks in CI/ops.

---

## 16. Limits worth remembering

- Max key and string value size: 512 MB (keep both far smaller).
- Max elements in a collection: 2³² − 1.
- Cluster: 16,384 slots; DB 0 only; multi-key ops need the same slot.
- Commands run on one main thread: one slow command delays every client.
- Pub/Sub has no persistence. Streams and lists are limited by RAM.
- Replication is asynchronous: an acknowledged write can still be lost on failover.
