# Caching Strategies

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A cache keeps a copy of data in a faster place (memory, closer to the user) so most reads skip the slow source of truth. A **caching strategy** answers two questions:

1. **Reads:** who loads data into the cache on a miss, the application or the cache?
2. **Writes:** when data changes, what happens to the cache and when does the database get the change?

| Strategy | Read path | Write path | Typical use |
|---|---|---|---|
| **Cache-aside** (lazy loading) | App checks cache → on miss reads DB → fills cache | App writes DB → **deletes** cache key | Default with Redis/Memcached |
| **Read-through** | App asks cache; **cache** loads from DB on miss | (paired with a write strategy) | Caffeine `LoadingCache`, Hazelcast `MapLoader`, DAX |
| **Write-through** | — | Write goes to cache **and** DB synchronously before acknowledging | Read-after-write heavy data; caches that own persistence |
| **Write-behind** (write-back) | — | Write goes to cache, acknowledged; DB updated **later** in batches | Counters, metrics, high write rates that tolerate loss |
| **Write-around** | Like cache-aside | Write goes to DB only; cache filled on the next read | Data written once, rarely read soon after (logs, uploads) |
| **Refresh-ahead** | Serve cached value; reload **before** expiry in the background | — | Hot keys that must never miss |

```
cache-aside                      read/write-through                write-behind
app ─get─► cache                 app ─► cache ─load/store─► DB     app ─► cache ··(batch, later)··► DB
 │  miss                                                            ack immediately
 └─read─► DB ─► app ─set─► cache
 write: DB, then DEL cache
```

## 2. Why It Matters for an Architect

- **Caching is the cheapest scalability win,** and the most common source of subtle bugs: stale data, races, miss storms, and data loss with write-behind.
- **Hit ratio decides everything.** At a 90% hit ratio the database sees 10% of reads; at 99% it sees 1%. That is a 10× difference in database capacity from 9 percentage points.
- The strategy you choose sets your **consistency guarantee**. A cache is a replica with no replication protocol; see [Consistency Models](../../01-fundamentals/consistency-models).
- Once the database relies on the cache to survive, **the cache becomes critical capacity**. A cold or failed cache can take the database down.

## 3. Scenario: Comparing Strategies

[`StrategiesDemo`](src/main/java/com/sysdesign/caching/StrategiesDemo.java) runs 20,000 operations: 90% reads, Zipf-distributed keys over 1,000 products. Each cache hit costs 1 ms and each database call 10 ms.

```
strategy                hit %  db reads db write RTs rows written  mean read
no cache                 0.0%     17980         2020         2020    10.00 ms
cache-aside             80.5%      3506         2020         2020     2.95 ms
read/write-through      89.6%      1863         2020         2020     2.04 ms
write-behind (1 s)      89.6%      1863          200         1808     2.04 ms
```

- **Cache-aside** cuts database reads by 80%. Its write path deletes the key, so the next read after a write is always a miss.
- **Write-through** keeps the freshly written value, so the hit ratio is higher. The cost: every write pays for both stores, and values that are written but never read still take up cache memory.
- **Write-behind** has the same reads but **10× fewer write round trips** (one batch per second), and repeated writes to a hot key collapse into one row.

## 4. Scenario: Write-Behind Durability

```
1,000 writes to 10 keys -> flush wrote 10 rows in 1 round trip(s)
500 more acknowledged writes, then the cache node dies before the next flush -> all 500 lost (10 keys), database still has 999
```

Write-behind turns the cache into the **primary copy** until the flush. Use it only where losing a window of writes is acceptable (view counters, analytics, rate-limit counts), or make the cache durable: Redis AOF with `appendfsync everysec` still loses about 1 s, plus replication. In the code, reads check the dirty queue before the database, so a reader never sees an older database value while a newer write is waiting to be flushed.

## 5. Scenario: The Cache-Aside Stale-Set Race

The database now has 80. A slow reader still sets the old value it read before the write:

```
plain set   -> cache serves 100 until the TTL expires (60 s)
with lease  -> cache serves 80 (miss, reloaded)  (the stale fill was rejected)
```

Timeline: reader T1 misses and reads `100` → writer T2 writes `80` and deletes the key → T1 resumes and sets `100`. The cache now contradicts the database until the TTL expires. Fixes:

| Fix | How |
|---|---|
| **TTL** (always) | Bounds how long any inconsistency can last |
| **Leases** ([`SimpleCache.lease`](src/main/java/com/sysdesign/caching/SimpleCache.java)) | A miss hands out a token; a delete invalidates it; a fill with a stale token is rejected (Facebook memcache, *Scaling Memcache at Facebook*, 2013) |
| **Versioned values** | Store `(version, value)` and only overwrite with a higher version (a compare-and-set or Lua script in Redis) |
| **Delayed double delete** | Delete again a few hundred ms after the write. Narrows the window but doesn't close it |
| **CDC-driven invalidation** | Delete cache keys from the database's change stream (Debezium → Kafka), so invalidation follows commit order |

## 6. Scenario: Why Writers Delete Instead of Set

```
set-on-write: database=4 cache=5 (wrong until expiry)
delete-on-write: both writers delete -> next read loads 4
```

Writers A and B update the database in order A then B, but their cache updates arrive in order B then A. **Delete is idempotent and order-independent,** and the next reader loads whatever is committed. Setting the cache on write is fine only when the cache owns the write (write-through through a single writer per key).

## 7. Scenario: TTL Jitter

```
fixed TTL     -> 10,000 keys expire in the same second (synchronized miss storm on the database)
TTL +/- 10%   ->   196 keys in the busiest second
```

Keys loaded together (cache warm-up, deploy, a batch job) expire together. Add random jitter to TTLs. Also use **request coalescing** so concurrent misses on one key cause one load (see [Reverse Proxy](../../03-load-balancing-and-proxies/reverse-proxy) and Caffeine's `get(key, loader)`).

## 8. Scenario: Refresh-Ahead for Hot Keys

```
cache-aside    -> 20 user-facing misses (every expiry, someone waits for the database)
refresh-ahead  -> 1 user-facing miss (cold start), 24 background refreshes at 80% of TTL
```

After 80% of the TTL, a read returns the cached value and triggers a reload. Users never wait on hot keys. The cost is reloading data that may not be read again, so use it for hot keys only. In Caffeine this is `refreshAfterWrite(24, SECONDS)` with `expireAfterWrite(30, SECONDS)`.

## 9. Failure Modes Every Cache Design Must Handle

| Problem | What happens | Mitigation |
|---|---|---|
| **Cache stampede / thundering herd** | A hot key expires; thousands of requests miss at once | Request coalescing / single flight, locks, refresh-ahead, stale-while-revalidate |
| **Cache penetration** | Requests for keys that don't exist always miss (often an attack) | Cache negative results briefly; Bloom filter of existing ids; validate input |
| **Cache avalanche** | Many keys expire together, or the cache restarts empty | TTL jitter, warm-up, persistent or replicated cache, rate-limit the DB path |
| **Hot key** | One key's traffic exceeds one cache node | Local L1 cache, replicate the key (`key#1..#N`), see [Consistent Hashing](../../03-load-balancing-and-proxies/consistent-hashing) |
| **Big key** | A 10 MB value blocks a single-threaded Redis and the network | Split, compress, paginate; keep values small |
| **Cache down** | All traffic hits the DB | Circuit breaker + fallback, DB load shedding, capacity plan assuming partial cache loss |

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Who loads | Cache-aside: simple, works with any cache, app controls it | Read-through: cleaner app code, the cache must know the loader |
| On write | Delete: safe under races, one extra miss | Update (write-through): warm cache, race-prone with multiple writers |
| When DB is written | Synchronous (through): durable, slower writes | Asynchronous (behind): fast, batched, can lose data |
| TTL | Short: fresher, more DB load | Long: better hit ratio, staler data; pair with explicit invalidation |
| Freshness | TTL only: simple, bounded staleness | Event-driven invalidation (CDC): near-real-time, more moving parts |

## 11. Anti-patterns

- **Caching without a TTL** "because we invalidate on write". Some invalidation will eventually be missed.
- **Setting the cache on write with multiple writers** (section 6).
- **Write-behind for money or orders.**
- **Caching everything.** Low-reuse data costs memory and lowers the hit ratio for everything else.
- **No plan for a cold cache.** A deploy that flushes the cache becomes a database outage.
- **Caching personal data under a shared key** (missing the user id in the key).
- **Treating the cache as the database** without persistence or replication.

## 12. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Cache-aside with annotations | Spring `@Cacheable` / `@CacheEvict` (see [Spring Cache Abstraction](../spring-cache-abstraction)) |
| Read-through, refresh-ahead, coalescing in-process | Caffeine `LoadingCache`, `refreshAfterWrite`, `AsyncLoadingCache` |
| Distributed cache | Redis via Lettuce/Jedis/Redisson, Spring Data Redis (see [Distributed Cache with Redis](../distributed-cache-redis)) |
| Read/write-through and write-behind data grids | Hazelcast `MapStore` (write-delay-seconds), Apache Ignite, Infinispan, Ehcache `CacheLoaderWriter` |
| Invalidation from change events | Debezium CDC → Kafka → consumer deletes keys |
| Stampede protection | Caffeine `get(key, fn)`, Redisson `RLock`, `sync = true` on `@Cacheable` |

## 13. Design Checklist

- [ ] Clear source of truth; the cache is disposable unless explicitly designed otherwise
- [ ] Strategy chosen per data type (read-heavy, write-heavy, loss-tolerant)
- [ ] Every entry has a TTL (with jitter); staleness budget agreed with the business
- [ ] Writers delete (or version) entries; race windows understood
- [ ] Stampede, penetration and avalanche protections in place
- [ ] Hit ratio, latency, evictions and memory monitored; alert on hit-ratio drops
- [ ] Database can survive a cold cache (or warm-up and load shedding exist)
- [ ] Cache keys include tenant/user where needed; no sensitive data in shared caches

## 14. Code Examples

| Class | Scenario |
|---|---|
| [`SimpleCache`](src/main/java/com/sysdesign/caching/SimpleCache.java) | TTL cache with hit/miss counters and leases |
| [`CacheAside`](src/main/java/com/sysdesign/caching/CacheAside.java) | Lazy loading with lease-protected fills, delete on write |
| [`ReadWriteThrough`](src/main/java/com/sysdesign/caching/ReadWriteThrough.java) | The cache loads and writes synchronously |
| [`WriteBehind`](src/main/java/com/sysdesign/caching/WriteBehind.java) | Coalesced batch flushes; data loss on crash |
| [`RefreshAhead`](src/main/java/com/sysdesign/caching/RefreshAhead.java) | Reload at 80% of TTL |
| [`StrategiesDemo`](src/main/java/com/sysdesign/caching/StrategiesDemo.java) | All scenarios, plus the Zipf workload generator |

### Run it

From `04-caching/`:

```bash
mvn test -pl caching-strategies
java -cp caching-strategies/target/classes com.sysdesign.caching.StrategiesDemo
```

---

## 15. Interview Questions

1. **Explain cache-aside, read-through, write-through and write-behind.**
   Who loads on a miss (the app or the cache) and when the DB gets writes (before the ack, synchronously, or later in batches). See the table in section 1.

2. **In cache-aside, why delete the key on write instead of updating it?**
   Concurrent writers can apply cache updates out of order and leave an old value. Delete is idempotent; the next read loads the committed value.

3. **Can cache-aside still serve stale data after a delete?**
   Yes: a slow reader can set an old value after the writer's delete. Bound it with a TTL; close it with leases or versioned writes.

4. **Should you update the DB or the cache first?**
   The DB first (source of truth), then delete the cache entry. Deleting first lets a reader reload the old value before the DB commit.

5. **When would you use write-behind?**
   High write rates where losing a few seconds of writes is acceptable (counters, metrics, last-seen timestamps). Never for payments or orders.

6. **What is a cache stampede and how do you prevent it?**
   Many concurrent misses on one expiring hot key. Use single-flight loading, locks, refresh-ahead, stale-while-revalidate and TTL jitter.

7. **What is cache penetration?**
   Repeated lookups for non-existent keys that always reach the DB. Cache negative results, use a Bloom filter, validate ids.

8. **How do you pick a TTL?**
   From the business's staleness budget and the data's change rate. Add jitter, and combine with explicit invalidation for data that must be fresh.

9. **How do you keep the cache consistent with the database across services?**
   Invalidate from the database's change stream (CDC/outbox), use short TTLs, and version values. Accept that it is eventually consistent.

10. **What metrics do you watch for a cache?**
    Hit ratio (overall and per key prefix), p99 latency, evictions, memory, key count, connection count, hot keys, and DB load when the hit ratio drops.

---

## 16. References

- Nishtala et al., *Scaling Memcache at Facebook* (NSDI 2013): leases, regional invalidation
- AWS whitepaper, *Database Caching Strategies Using Redis*
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 5 and 11
- Caffeine wiki, *Refresh* and *Population*
- Hazelcast docs, *MapStore: write-through and write-behind*
- Vattani et al., *Optimal Probabilistic Cache Stampede Prevention* (XFetch, VLDB 2015)
