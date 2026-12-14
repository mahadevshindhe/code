# Distributed Cache with Redis

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

An in-process cache (Caffeine) lives inside one JVM: it is fast, but each instance has its own copy, the cache is lost on restart, and its size is limited by the heap. A **distributed cache** is a separate tier shared by every instance of every service:

```
 app-1 ─┐                      ┌─ primary A (slots 0-5460)      ── replica A'
 app-2 ─┼── network (~0.2-1 ms) ┼─ primary B (slots 5461-10922)  ── replica B'
 app-3 ─┘                      └─ primary C (slots 10923-16383) ── replica C'
```

**Redis** is the default choice: an in-memory data structure server.
- **Single-threaded command execution**: every command is atomic, and one slow command (`KEYS *`, a huge `DEL`) blocks everyone. Redis 6+ uses I/O threads for network reads and writes only.
- **Data structures:** strings, hashes, lists, sets, sorted sets, streams, bitmaps, HyperLogLog, geo, JSON (via a module or Redis Stack).
- **Expiry** per key; **eviction** policies when `maxmemory` is reached (see [Cache Eviction Policies](../cache-eviction-policies)).
- **Persistence** (optional): RDB snapshots, AOF log.
- **High availability:** asynchronous replication + **Sentinel** (failover for one primary) or **Cluster** (sharding over 16,384 hash slots + failover).

Alternatives: **Memcached** (multi-threaded, strings only, no persistence or replication, client-side sharding), **Valkey** (the Linux Foundation fork of Redis after the 2024 license change; protocol compatible), **Dragonfly**, **KeyDB**, **Hazelcast/Infinispan** (Java data grids), and managed services (ElastiCache/MemoryDB, Azure Cache for Redis, Memorystore).

## 2. Why It Matters for an Architect

- It is shared state for stateless services: **caching, sessions, rate limits, locks, leaderboards, queues, pub/sub, idempotency keys**.
- **Every call is a network round trip.** Design for few round trips: pipelining, MGET, hashes, Lua scripts.
- Its **consistency is weaker than it looks:** replication is asynchronous, so a failover can lose acknowledged writes. That decides what you may store there.
- **Sharding constrains data modeling:** multi-key operations only work within one hash slot.
- Operational limits (memory, single thread, big keys, hot keys, connection counts) become design constraints at scale.

## 3. Scenario: Redis Over the Wire

[`MiniRedis`](src/main/java/com/sysdesign/redis/server/MiniRedis.java) is a small Redis subset behind a real **RESP** TCP server ([`RespServer`](src/main/java/com/sysdesign/redis/server/RespServer.java)). It supports strings, TTLs, INCR and `WATCH/MULTI/EXEC`. Because it speaks real RESP, standard clients such as `redis-cli -p <port>` should be able to connect, though only these commands exist:

```
> SET session:abc {"user":42} EX 1800              OK
> GET session:abc                                  "{"user":42}"
> TTL session:abc                                  (integer) 1800
> SET session:abc other NX                         (nil)
> INCR page:views                                  (integer) 1
> INCR page:views                                  (integer) 2
> INCR session:abc                                 (error) ERR value is not an integer or out of range
> GET missing                                      (nil)
```

RESP is text-framed and simple: `*3\r\n$3\r\nSET\r\n$3\r\nkey\r\n$5\r\nvalue\r\n` → `+OK\r\n`. The [`Resp`](src/main/java/com/sysdesign/redis/server/Resp.java) codec is about 150 lines. RESP3 (Redis 6+) adds maps, sets, doubles and push messages for client-side caching.

## 4. Scenario: Pipelining

```
one round trip per command: 1808 ms
pipelined:                    80 ms  (23x faster on loopback; the gap grows with real network latency)
```

Without pipelining, each command waits for its reply. With it, the client sends N commands and then reads N replies, so the cost is about one round trip plus the server's CPU time. Over a 0.5 ms cross-AZ link, 10,000 sequential commands take at least 5 seconds of pure waiting. Exact timings vary by machine; the ratio is the point.

Ways to save round trips: pipelining (Lettuce is asynchronous and pipelines automatically), multi-key commands (`MGET`, `MSET`, `HMGET`), hashes instead of many small keys, and Lua scripts / Redis Functions for read-modify-write logic.

## 5. Scenario: Distributed Lock and Fencing

[`RedisLock`](src/main/java/com/sysdesign/redis/patterns/RedisLock.java) + [`FencedStorage`](src/main/java/com/sysdesign/redis/patterns/FencedStorage.java):

```
A acquires the lock (TTL 10 s), fencing token 1; B tries too -> refused
A stalls for 15 s (GC pause, slow disk): the lock expires while A still thinks it holds it
B acquires it (fencing token 2) and writes -> accepted
A wakes up and writes with token 1 -> rejected by the fencing check
A releases safely (token check) -> not its lock, nothing deleted; B still holds the lock: true
if A had just run DEL: B's lock is gone and C acquires it while B is still working -> true
```

1. **Acquire:** `SET lock:x <random-token> NX PX 10000`. The TTL guarantees a crashed holder can't block everyone forever.
2. **Release only your own lock:** check the token and delete atomically, using a Lua script (`if redis.call('get',KEYS[1])==ARGV[1] then return redis.call('del',KEYS[1]) end`) or `WATCH/MULTI/EXEC` as here. A plain `DEL` can delete someone else's lock.
3. **The TTL can expire while the holder still runs** (GC pause, network stall). No lock service can prevent this. The protected resource must reject stale holders using a **fencing token** (a monotonically increasing number checked on write).
4. **Redlock** (lock across 5 independent Redis nodes) improves availability but still depends on timing assumptions (Kleppmann vs Antirez debate). For correctness-critical locks, use a consensus system (ZooKeeper, etcd) or database row locks, plus fencing.

## 6. Scenario: Redis Cluster Sharding

[`Cluster`](src/main/java/com/sysdesign/redis/cluster/Cluster.java), [`ClusterClient`](src/main/java/com/sysdesign/redis/cluster/ClusterClient.java), [`Crc16`](src/main/java/com/sysdesign/redis/cluster/Crc16.java):

```
30,000 keys -> {node-a=10016, node-b=9979, node-c=10005}, redirects: 0
slot("user:42")=15880   slot("{user:42}:cart")=15880   slot("{user:42}:profile")=15880
MGET {user:42}:cart {user:42}:profile -> [3 items, Ada]
MGET user:1 user:2 -> (error) CROSSSLOT Keys in request don't hash to the same slot
reshard slot 15880 (3 keys) from node-c to node-a; the client's cached table is now stale
GET user:42 -> x after 1 MOVED redirect
GET user:42 again -> 0 redirects (table updated)
```

- `slot = CRC16(key) mod 16384`. Slots, not keys, are assigned to nodes, so resharding moves whole slots. This is pre-partitioning rather than a hash ring (compare [Consistent Hashing](../../03-load-balancing-and-proxies/consistent-hashing)).
- **Hash tags** `{...}`: only the tagged part is hashed, so related keys land in one slot. This enables `MGET`, transactions and Lua scripts across them. Overusing one tag creates a hot slot.
- **Smart clients** cache the slot table and go straight to the owner. After resharding or failover, a node answers `MOVED slot host:port`; the client updates its table and retries. During a live migration, `ASK` redirects handle keys already moved.
- A `KEYS`/`SCAN` over the whole cluster needs fan-out to every node.

## 7. Scenario: Async Replication and Failover

[`ReplicatedRedis`](src/main/java/com/sysdesign/redis/replication/ReplicatedRedis.java):

```
async (replica 50 writes behind) -> 50 acknowledged writes lost, counter = 950
WAIT 1 after every write          -> 0 lost, counter = 1000 (each write now waits for the replica)
```

The primary acknowledges first and replicates afterwards. When Sentinel or Cluster promotes a replica, whatever was still in the replication stream is gone. The client was told `OK` and the data no longer exists. `WAIT numreplicas timeout` makes the client wait for replicas, which narrows the window. It is not a consensus protocol, though: a partitioned primary can still accept writes, and `min-replicas-to-write` limits that. Treat Redis as a **cache or a best-effort store**. For durable, strongly consistent data, use a database, or **MemoryDB** / Redis with a Raft-based design if that guarantee is truly needed.

## 8. Using Redis Well

| Use case | Redis feature | Notes |
|---|---|---|
| Cache-aside objects | `GET`/`SET EX`, or a hash per object | Serialize compactly (JSON, Protobuf, Kryo); include a version in the key for schema changes (`v2:user:42`) |
| Sessions | Hash + `EXPIRE` | Spring Session Data Redis |
| Rate limiting | `INCR` + `EXPIRE`, or Lua token bucket | Atomic in one round trip |
| Leaderboards | Sorted set `ZINCRBY`, `ZREVRANGE` | O(log N) |
| Counters / unique visitors | `INCR`, HyperLogLog `PFADD` | HLL: ~12 KB per counter, 0.81% error |
| Idempotency keys | `SET key NX EX 86400` | See [REST API Design](../../02-networking-and-apis/rest-api-design) |
| Queues / events | Streams `XADD`/`XREADGROUP` | Consumer groups; not a Kafka replacement at scale |
| Pub/sub invalidation | `PUBLISH`, client-side caching (`CLIENT TRACKING`) | Fire-and-forget: missed messages are gone |

**Operational rules:** set `maxmemory` and a `maxmemory-policy`; never run `KEYS` (use `SCAN`); avoid big keys (> 1 MB) and huge collections (use `UNLINK` for async delete); watch hot keys; pool connections (or use Lettuce's single multiplexed connection); set client timeouts; monitor `used_memory`, `evicted_keys`, `keyspace_hits/misses`, `connected_clients`, `instantaneous_ops_per_sec`, replication lag and slow log.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Local vs distributed | Caffeine: ~100 ns, per-instance copy | Redis: ~0.5 ms, shared, survives app restarts |
| Topology | Single primary + Sentinel: simple, all commands work | Cluster: scales out writes and memory; multi-key limits, smart clients |
| Persistence | None: fastest, pure cache | RDB/AOF: warm restarts; fork and disk costs |
| Client | Lettuce: async, Netty, thread-safe shared connection (Spring default) | Jedis: simple, blocking, pooled; Redisson: high-level objects, locks, maps |
| Value format | JSON: readable, larger | Binary (Protobuf/Kryo/Smile): compact, needs schema care |
| Durability | Async replication: fast, can lose writes | `WAIT` / MemoryDB: safer, slower |

## 10. Anti-patterns

- **`KEYS *` in production,** which blocks the single thread.
- **Big keys and unbounded collections** (a list that grows forever, a 50 MB JSON value).
- **Redis as the system of record** for data you can't afford to lose.
- **Plain `DEL` to release locks;** locks without fencing for correctness-critical work.
- **One round trip per item in loops** instead of pipelining or MGET.
- **No TTL on cache keys,** or no `maxmemory`, so memory fills and writes fail.
- **Cross-slot designs** discovered after moving to Cluster.
- **Java default serialization** (`JdkSerializationRedisSerializer`): large, fragile, and a deserialization security risk.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Client | **Lettuce** (Spring Boot default), Jedis, Redisson |
| Spring integration | Spring Data Redis: `RedisTemplate`, `StringRedisTemplate`, `RedisCacheManager` (see [Spring Cache Abstraction](../spring-cache-abstraction)), repositories |
| Sessions | Spring Session Data Redis |
| Locks / rate limits | Redisson `RLock` (watchdog lease renewal), `RRateLimiter`; Bucket4j with Redis; ShedLock for scheduled jobs |
| Serialization | `GenericJackson2JsonRedisSerializer` / `Jackson2JsonRedisSerializer`, `StringRedisSerializer` for keys |
| Testing | Testcontainers `redis` / `valkey` images |
| Observability | Micrometer Lettuce metrics, Redis `INFO`, `SLOWLOG`, `LATENCY DOCTOR`, redis_exporter for Prometheus |

## 12. Design Checklist

- [ ] What is stored in Redis, and is losing it acceptable? (cache vs store)
- [ ] `maxmemory`, eviction policy, TTLs on every cache key
- [ ] Key naming convention with version and tenant (`v1:tenant:entity:id`); hash tags planned for Cluster
- [ ] Value size limits; no big keys; collections bounded
- [ ] Round trips minimized (pipelining, MGET, hashes, Lua)
- [ ] HA: replicas in other AZs, Sentinel/Cluster, failover tested; app survives Redis being down (fallback to DB with limits)
- [ ] Client timeouts, connection pooling, retry policy (with jitter)
- [ ] TLS and AUTH/ACLs on; no public exposure
- [ ] Monitoring of memory, evictions, hit ratio, latency, slow log, replication lag

## 13. Code Examples

| Package | Scenario |
|---|---|
| [`server`](src/main/java/com/sysdesign/redis/server) | MiniRedis engine (strings, TTL, INCR, WATCH/MULTI/EXEC), RESP codec, TCP server, client with pipelining |
| [`patterns`](src/main/java/com/sysdesign/redis/patterns) | Lock with token-checked release; fencing-token storage |
| [`cluster`](src/main/java/com/sysdesign/redis/cluster) | CRC16 hash slots, hash tags, MOVED / CROSSSLOT, slot migration, smart client |
| [`replication`](src/main/java/com/sysdesign/redis/replication) | Async replication stream, WAIT, failover data loss |

### Run it

From `04-caching/`:

```bash
mvn test -pl distributed-cache-redis
java -cp distributed-cache-redis/target/classes com.sysdesign.redis.RedisDemo
```

---

## 14. Interview Questions

1. **Why is Redis fast even though it is single-threaded?**
   In-memory data structures, no locks, an event loop with epoll, and simple commands. The bottleneck is usually the network, which pipelining and I/O threads address.

2. **Redis vs Memcached?**
   Redis has data structures, persistence, replication, Cluster, scripting and pub/sub. Memcached is multi-threaded, strings only, a simple LRU cache sharded by clients.

3. **How does Redis Cluster shard data?**
   CRC16(key) mod 16384 slots, with slots assigned to primaries. Clients cache the slot map and follow MOVED/ASK redirects. Hash tags co-locate related keys.

4. **Can Redis lose data you wrote successfully?**
   Yes. Replication is asynchronous, so failover loses the un-replicated tail, and AOF `everysec` can lose about 1 s on a crash. `WAIT` reduces this but doesn't make Redis strongly consistent.

5. **How do you implement a distributed lock with Redis?**
   `SET key token NX PX ttl`; release with an atomic compare-and-delete; renew for long work (Redisson's watchdog). Use fencing tokens at the resource, because a lease can expire under a paused holder.

6. **What is a hot key and how do you handle it?**
   One key with a large share of traffic overloads one shard. Use a local L1 cache, split or replicate the key (`key#1..N`), read from replicas, and Redis 7 client-side caching.

7. **What is a big key and why is it a problem?**
   A large value or collection. It blocks the single thread on read and delete, skews memory, and slows replication and migration. Split it, use `UNLINK`, and scan big keys regularly.

8. **How would you store a user session in Redis?**
   A hash per session with an expiry refreshed on activity, a key with a random session id, TLS + AUTH, and Spring Session for integration.

9. **Pipelining vs transactions vs Lua?**
   Pipelining saves round trips but isn't atomic. `MULTI/EXEC` is atomic but can't read in the middle (use WATCH for optimistic checks). Lua/Functions run read-modify-write atomically on the server.

10. **What happens when Redis runs out of memory?**
    It evicts per `maxmemory-policy`, or rejects writes with `noeviction`. Without `maxmemory`, the OS may kill it. Monitor and size with headroom for replication buffers and fork copy-on-write.

---

## 15. References

- Redis docs: *Redis cluster specification*, *Replication*, *Persistence*, *Distributed locks with Redis*, *Pipelining*, *Client-side caching*, *RESP protocol spec*
- Martin Kleppmann, *How to do distributed locking* (2016), and Salvatore Sanfilippo's reply *Is Redlock safe?*
- Josiah Carlson, *Redis in Action* (Manning)
- Spring Data Redis and Lettuce reference documentation
- AWS, *ElastiCache best practices* and *MemoryDB durability*
