# Cache Eviction Policies

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A cache is smaller than the data behind it. When it is full and a new entry arrives, the **eviction policy** decides which entry to drop. Separately, **expiration** (TTL) removes entries that are too old to trust, whether or not the cache is full.

| Policy | Evicts | Strength | Weakness |
|---|---|---|---|
| **FIFO** | Oldest insertion | Trivial, no work on hits | Ignores popularity |
| **Random** | A random entry | No metadata at all | Same; surprisingly not terrible |
| **LRU** | Least recently used | Adapts fast to changing popularity; O(1) | A one-off scan flushes the hot set |
| **LFU** | Least frequently used | Keeps long-term popular items | Old counts linger after popularity shifts; needs aging |
| **SLRU / 2Q** | LRU with probation + protected segments | Scan resistant, adaptive | Segment sizes to tune |
| **ARC** | Adapts between recency and frequency with ghost lists | Self-tuning | Patent history, more memory (ZFS uses it) |
| **W-TinyLFU** | Admission by a frequency sketch + SLRU main region | Near-optimal on most traces, tiny memory | More complex; this is **Caffeine's** policy |
| **OPT / Belady** | Entry used furthest in the future | Provably optimal | Needs the future: offline only, used as a benchmark |

**Eviction ≠ expiration.** Redis, for example, uses `maxmemory-policy` (`allkeys-lru`, `allkeys-lfu`, `volatile-ttl`, `noeviction`, ...) for eviction, and lazy plus active expiry for TTLs.

## 2. Why It Matters for an Architect

- **Hit ratio is the cache's whole value,** and with a fixed memory budget the policy decides it. Section 3 shows a 23-point spread between policies on the same trace.
- **Workloads differ:** product catalogs are skewed and stable (frequency wins), news feeds shift hourly (recency wins), analytics jobs scan (scan resistance matters).
- **Memory is the cost.** Sizing the cache (section 4) is a capacity decision with diminishing returns.
- **TTL handling affects memory and correctness:** expired keys that are never read can fill memory and trigger evictions of live data (section 6).
- `noeviction` in Redis means **writes fail** when memory is full. For a cache that is usually wrong; for a primary store it is right.

## 3. Scenario: Policies on Three Workloads

[`EvictionDemo`](src/main/java/com/sysdesign/eviction/EvictionDemo.java) uses 10,000 keys, a cache of 500 entries (5%) and 200,000 requests:

```
trace             FIFO     LRU     LFU    SLRU  OPT (Belady)
zipf             41.0%   45.5%   54.2%   53.9%         65.7%
zipf + scans     38.5%   41.5%   54.3%   53.8%         65.7%
shifting         40.9%   45.4%   31.6%   52.9%         65.4%
```

- **zipf** (skewed, stable popularity, like most real workloads): frequency beats recency. LFU and SLRU hold the long-term hot set; LRU wastes space on keys that were touched once recently.
- **zipf + scans** (a 1,000-key one-time scan every 2,000 requests, such as a report, crawler or batch job; scan requests aren't counted because they can never hit): **LRU drops 4 points**, while SLRU and LFU don't move. In SLRU the scan only churns the small probation segment.
- **shifting** (the hot set changes halfway): **LFU collapses to 31.6%**. Its old keys have huge counts and are never evicted. Real LFU implementations decay counts over time (Redis `lfu-decay-time`, TinyLFU's periodic halving).
- **OPT** shows how much any policy leaves on the table. W-TinyLFU typically gets within a few points of it.

## 4. Scenario: Cache Size vs Hit Ratio

```
  100 entries ( 1% of keys) ->  26.0%
  500 entries ( 5% of keys) ->  45.5%
 1000 entries (10% of keys) ->  55.6%
 2000 entries (20% of keys) ->  66.8%
 5000 entries (50% of keys) ->  83.8%
```

The hit-ratio curve is concave on skewed data: each doubling buys less. Measure the curve on a production trace (or simulate it, as here) before buying memory. Also, misses are what reach the database: going from 66.8% to 83.8% halves database load (33% of requests miss → 16%).

## 5. Scenario: Redis's Approximated LRU

[`SampledLruCache`](src/main/java/com/sysdesign/eviction/SampledLruCache.java):

```
samples=1  (random) ->  41.1%
samples=3           ->  44.5%
samples=5           ->  45.1%
samples=10          ->  45.4%
exact LRU            ->  45.5%
```

Redis doesn't keep a linked list across millions of keys. It stores a 24-bit access clock per key and, when it must evict, samples `maxmemory-samples` keys (default 5) and drops the oldest. 5 samples get within half a point of exact LRU at almost no memory cost. Redis also keeps a small pool of good candidates between evictions. `allkeys-lfu` uses the same 24 bits for a logarithmic counter with decay.

## 6. Scenario: TTL Expiry, Lazy vs Active

[`TtlCache`](src/main/java/com/sysdesign/eviction/TtlCache.java), with 10,000 session keys (10 s TTL, never read again) plus 1,000 long-lived keys:

```
lazy only               -> after 60 s, 10,000 expired keys still use memory
lazy + active (10 Hz)   -> after 11 s: 6,851   after 12 s: 4,187   after 20 s: 175
```

- **Lazy expiry:** check the TTL on read and delete if expired. Free, but keys nobody reads stay forever.
- **Active expiry (Redis):** 10 times a second, sample 20 keys that have a TTL, delete the expired ones, and repeat immediately if more than 25% were expired. The cycle is time-bounded so it never blocks the server. Memory used by expired keys converges quickly without scanning the whole keyspace.
- Caffeine uses a **timer wheel** for O(1) expiry and cleans up during normal reads and writes.

## 7. Implementing LRU and LFU (Interview Classics)

- **LRU in O(1):** a hash map to a doubly linked list. Move to the head on access; evict the tail. In Java that is `LinkedHashMap(cap, 0.75f, true)` + `removeEldestEntry` ([`LruCache`](src/main/java/com/sysdesign/eviction/LruCache.java)). For concurrency, use Caffeine rather than wrapping it in `synchronized`.
- **LFU in O(1):** a map from key to count, and a map from count to an insertion-ordered set of keys, plus the current minimum count ([`LfuCache`](src/main/java/com/sysdesign/eviction/LfuCache.java)). New keys reset the minimum to 1.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Recency vs frequency | LRU: adapts instantly, scan-vulnerable | LFU: stable hot sets, needs aging |
| Exactness | Exact LRU: best ratio, list maintenance on every hit | Sampled: almost as good, nearly free (Redis) |
| Concurrency | Strict ordering needs locks on every read | Buffered/approximate updates (Caffeine's read buffers) scale across cores |
| Admission | Admit everything | Admission filter (TinyLFU): one-hit wonders never displace hot entries |
| Expiry | Lazy only: no background cost | Lazy + active: bounded memory for unread expired keys |

## 9. Anti-patterns

- **Hand-rolled `synchronized` LRU maps in production.** Use Caffeine.
- **Unbounded caches** (`ConcurrentHashMap` as a cache): a memory leak with extra steps.
- **LFU without decay** for data whose popularity changes.
- **Choosing a policy without measuring** on a real trace.
- **Redis `noeviction` for a cache** (writes start failing), or **`volatile-*` policies when most keys have no TTL** (nothing is evictable).
- **Expecting TTL to free memory instantly** in lazy-only systems.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| In-process cache | **Caffeine**: W-TinyLFU, `maximumSize`, `maximumWeight` + `weigher`, `expireAfterWrite/Access`, `expireAfter(Expiry)`, `recordStats()` |
| Simple LRU | `LinkedHashMap` access order (single-threaded) |
| Off-heap / tiered | Ehcache 3 (heap, off-heap, disk tiers), Chronicle Map |
| Redis | `maxmemory`, `maxmemory-policy allkeys-lfu|allkeys-lru`, `maxmemory-samples`, `lfu-log-factor`, `lfu-decay-time`; `INFO stats` (`evicted_keys`, `expired_keys`, `keyspace_hits/misses`) |
| Metrics | Micrometer `CaffeineCacheMetrics` (hit ratio, evictions) |

## 11. Design Checklist

- [ ] Every cache is bounded (by entries or weight)
- [ ] Policy matches the access pattern (skewed and stable, shifting, scans)
- [ ] Size chosen from a hit-ratio curve, not a guess
- [ ] TTLs set; expired-key memory understood (lazy vs active)
- [ ] Hit ratio, evictions and expirations exported as metrics
- [ ] Redis `maxmemory-policy` set deliberately (cache: `allkeys-lfu/lru`; store: `noeviction`)

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`FifoCache`](src/main/java/com/sysdesign/eviction/FifoCache.java), [`LruCache`](src/main/java/com/sysdesign/eviction/LruCache.java) | `LinkedHashMap` in insertion vs access order |
| [`LfuCache`](src/main/java/com/sysdesign/eviction/LfuCache.java) | O(1) LFU with frequency buckets |
| [`SlruCache`](src/main/java/com/sysdesign/eviction/SlruCache.java) | Segmented LRU (probation + protected) |
| [`SampledLruCache`](src/main/java/com/sysdesign/eviction/SampledLruCache.java) | Redis-style approximated LRU |
| [`Belady`](src/main/java/com/sysdesign/eviction/Belady.java) | Offline optimal policy |
| [`TtlCache`](src/main/java/com/sysdesign/eviction/TtlCache.java) | Redis-style lazy + active expiry |
| [`Traces`](src/main/java/com/sysdesign/eviction/Traces.java) | Zipf, scan and shifting workloads; hit-ratio simulator |

### Run it

From `04-caching/`:

```bash
mvn test -pl cache-eviction-policies
java -cp cache-eviction-policies/target/classes com.sysdesign.eviction.EvictionDemo
```

---

## 13. Interview Questions

1. **Implement an LRU cache with O(1) get and put.**
   A hash map + a doubly linked list (or `LinkedHashMap` with `accessOrder=true` and `removeEldestEntry`). Move to the front on access; evict from the back.

2. **LRU vs LFU: when does each win?**
   LFU on stable skewed popularity; LRU when popularity shifts. LRU is hurt by scans; LFU needs decay.

3. **What is cache pollution from a scan, and how do you prevent it?**
   One-time keys push out the hot set. Use segmented LRU / 2Q / ARC / TinyLFU admission, or bypass the cache for bulk reads.

4. **How does Redis evict keys?**
   Per `maxmemory-policy`: approximate LRU or LFU by sampling (`maxmemory-samples`), over all keys or only keys with a TTL, or random, or `volatile-ttl`, or `noeviction` (writes fail).

5. **How does Redis expire keys?**
   Lazily on access, plus an active cycle that samples keys with TTLs 10×/s and repeats while more than 25% of the sample is expired.

6. **What does Caffeine use, and why is it better than LRU?**
   W-TinyLFU: a small admission window (LRU) + a frequency sketch deciding admission into an SLRU main region. It is scan resistant, adapts to shifts, and keeps very little metadata.

7. **What is Belady's algorithm?**
   Evict the item used furthest in the future. It is optimal but needs the future, so it is used to benchmark real policies.

8. **How big should the cache be?**
   Plot hit ratio vs size on real traces, find the knee, and size for the miss rate the database can handle, with headroom for losing a node.

9. **TTL vs eviction?**
   TTL bounds staleness (correctness). Eviction bounds memory (capacity). You need both.

10. **Why not use a ConcurrentHashMap as a cache?**
    It is unbounded, has no expiry and no stats, and grows until the JVM runs out of heap.

---

## 14. References

- L. A. Belady, *A Study of Replacement Algorithms for a Virtual-Storage Computer* (1966)
- Einziger, Friedman, Manes, *TinyLFU: A Highly Efficient Cache Admission Policy* (2017); Caffeine wiki, *Efficiency*
- Megiddo, Modha, *ARC: A Self-Tuning, Low Overhead Replacement Cache* (FAST 2003)
- Johnson, Shasha, *2Q: A Low Overhead High Performance Buffer Management Replacement Algorithm* (VLDB 1994)
- Shah, Mitra, Matani, *An O(1) algorithm for implementing the LFU cache eviction scheme* (2010)
- Redis docs, *Key eviction* and *EXPIRE: how Redis expires keys*
