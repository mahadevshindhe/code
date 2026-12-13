# Consistent Hashing

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

You have keys (user ids, cache keys, session ids, partition keys) and N nodes (cache servers, shards, backends). You need a function `key → node` that:
1. spreads keys **evenly**,
2. needs **no lookup table** (any client computes it locally), and
3. moves **as few keys as possible** when nodes are added or removed.

The obvious answer, `hash(key) mod N`, fails rule 3. Going from 4 to 5 nodes changes `mod` for about 80% of keys. For a cache that means 80% misses at once, all falling on the database.

**Consistent hashing** (Karger et al., 1997) maps both nodes and keys onto the same circular hash space, the **ring**. A key belongs to the first node found clockwise from the key's position.

```
                0
          D ·       · A          key k1 → next node clockwise = A
       ·                ·        add node E between C and D:
     k3                   k1       only keys in the arc (C, E] move to E;
       ·                ·          all other keys stay where they were
          C ·       · B
              k2
```

Adding a node takes over part of one neighbour's arc, and removing a node hands its arc to the next node. About **1/N of the keys move**, which is the minimum possible.

### Virtual nodes

With one point per node, arcs have very unequal lengths, so load is uneven. Each physical node is therefore placed at **many** points (virtual nodes, typically 100–256). This:
- evens out the load (scenario 3),
- spreads a failed node's keys across **all** survivors instead of dumping them on one neighbour (scenario 2),
- allows **weights**: a bigger machine gets more virtual nodes.

### The family

| Algorithm | Lookup | Memory | Movement | Arbitrary node names | Notes |
|---|---|---|---|---|---|
| `hash mod N` | O(1) | none | ~all keys | yes | Fine if N never changes |
| **Ring + virtual nodes** | O(log V) | V points | ~1/N | yes | Dynamo, Cassandra, Riak, Memcached clients (ketama), Envoy `RING_HASH` |
| **Rendezvous (HRW)** | O(N) | none | ~1/N | yes | Simple, no vnodes; good for small N; used for CDN and edge selection |
| **Jump hash** | O(log N) | none | ~1/N, perfect balance | **no**: buckets 0..N-1, add/remove only at the end | Sharded storage with numbered shards |
| **Maglev** | O(1) table lookup | table of size M | near-minimal | yes | Google's L4 LB, Envoy `MAGLEV` |
| **Bounded loads** | ring + walk | ring + load counts | ~1/N | yes | Caps any node at c × average |

## 2. Why It Matters for an Architect

- **Distributed caches:** scaling a Memcached/Redis fleet without a miss storm. Redis Cluster instead uses 16,384 fixed **hash slots** that move between nodes, which is pre-partitioning, a related idea.
- **Partitioning databases:** Dynamo, Cassandra, Riak and ScyllaDB place data and replicas on a token ring. Kafka and many sharded databases use fixed partitions plus a mapping instead.
- **Load balancing with affinity:** routing the same user, session or cache key to the same backend for locality, while surviving backend churn (Envoy ring hash/Maglev, NGINX `hash ... consistent`, HAProxy `hash-type consistent`).
- **Stateful stream processing and sharded workers:** assigning entities to workers.
- The design question is always: **what happens to the keys when membership changes?**

## 3. Scenario: Adding a Node

[`HashingDemo`](src/main/java/com/sysdesign/hashing/HashingDemo.java) with 100,000 keys, scaling from 4 to 5 nodes:

```
hash mod N                          80.0%
consistent hash ring (200 vnodes)   18.8%
rendezvous hashing                  19.9%
jump hash                           19.7%
With a cache, every moved key is a miss that falls through to the database.
```

With `mod N`, a key stays only if `h mod 4 == h mod 5`, which is true for about 1 in 5 keys. All three consistent schemes move close to the theoretical minimum of 1/5.

## 4. Scenario: A Node Dies

```
ring: 19,759 keys of cache-2 re-homed {cache-0=5491, cache-1=6029, cache-3=3390, cache-4=4849}; keys moved between survivors: 0
mod N: 80% of ALL keys move, including ones on healthy nodes
```

- Only the dead node's keys move, and thanks to virtual nodes they spread across **all** survivors. With one point per node, the single clockwise neighbour would take the whole extra load and might fall over next (a cascading failure).
- With `mod N`, losing one node reshuffles keys on healthy nodes too.

## 5. Scenario: Balance vs Virtual Nodes

[`ConsistentHashRing`](src/main/java/com/sysdesign/hashing/ConsistentHashRing.java), 10 nodes, 100,000 keys:

```
vnodes/node        min keys     max keys    max/avg
1                       769        17616       1.76
10                     5774        15734       1.57
100                    8414        12597       1.26
1000                   9368        10641       1.06
```

Imbalance shrinks roughly with 1/√(virtual nodes). The cost is ring size (memory, O(log V) lookups, and the time to rebuild the ring on membership changes). 100–256 per node is the usual compromise. Cassandra moved from 256 to 16 tokens per node in 4.0, with a smarter token allocation algorithm in place of pure randomness.

The **hash function** matters too. Java's `String.hashCode()` is 32-bit and clusters similar keys (`user:1`, `user:2`), so [`Hashing`](src/main/java/com/sysdesign/hashing/Hashing.java) uses a 64-bit FNV-1a with a Murmur finalizer. Production libraries use MurmurHash3, xxHash or MD5 (ketama).

## 6. Scenario: Bounded Loads

[`BoundedLoadRing`](src/main/java/com/sysdesign/hashing/BoundedLoadRing.java), deliberately with only 1 virtual node per node:

```
plain ring: busiest node 17,616 keys (1.76x average)
bounded c=1.25: busiest node 12,500 keys (1.25x average)
```

A node may hold at most `c × average` (here 1.25×). When a key's node is full, it goes to the next node clockwise with room. Consistency is kept for most keys and the imbalance is guaranteed to be bounded. This matters for **hot keys and skewed traffic**, where virtual nodes alone don't help, because one popular key always hashes to one place. HAProxy (`hash-balance-factor`), Google Cloud Pub/Sub and Vimeo's video serving use it.

## 7. Scenario: Weights and Replicas

```
keys per node (large has weight 2): {large=47505, small-1=28147, small-2=24348}
replicas (N=3, distinct nodes clockwise): cart:alice -> [D, F, B]   cart:bob -> [E, C, D]   cart:carol -> [C, B, E]
```

- **Weights** = more virtual nodes for bigger machines.
- **Replication (Dynamo style):** store a key on the first N **distinct physical** nodes clockwise, its *preference list*. Skip virtual nodes of a machine already chosen. Production systems also make sure replicas land in different racks or zones. If the first replica is down, the next node in the list accepts the write temporarily (sloppy quorum + hinted handoff) and passes it back when the owner recovers. See [CAP and PACELC](../../01-fundamentals/cap-and-pacelc).

## 8. Hot Keys: What Consistent Hashing Doesn't Fix

Consistent hashing balances **keys**, not **traffic**. If one key (a celebrity's profile, a flash-sale product) gets 50% of requests, its node is overloaded however good the ring is. Remedies:
- Replicate hot keys to several nodes and read from any (key salting: `product:42#1..#8`).
- A local in-process cache (Caffeine) in front of the distributed cache.
- Bounded loads for request routing.
- Detect hot keys (Redis `--hotkeys`, client-side sampling) and handle them explicitly.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Partitioning | Consistent hashing: no coordinator, clients compute placement | Fixed partitions/slots + mapping table (Redis Cluster, Kafka, Vitess): explicit control and easy rebalancing; needs a metadata service |
| Algorithm | Ring + vnodes: flexible, supports weights and replicas | Jump/Maglev: faster, better balance; fewer membership options |
| Virtual nodes | Many: even load, smooth failover | Few: smaller ring, faster rebuilds, more skew |
| Affinity routing | Hash-based: locality, cache hits | Load-based (least-conn, P2C): even load; lose locality |
| Membership source | Static config: simple | Discovery (ZooKeeper, etcd, Consul, gossip): dynamic; every client must see the same membership or keys route inconsistently |

## 10. Anti-patterns

- **`hash % N` for anything that scales** (caches, shards).
- **One point per node,** which gives uneven load and a neighbour that absorbs a whole failed node.
- **Weak hash functions** (`String.hashCode`, CRC on short keys).
- **Clients with different views of membership,** so the same key goes to different nodes. Version the ring, or distribute membership from one source.
- **Assuming consistent hashing solves hot keys.**
- **Rebalancing data without throttling.** Moving 1/N of the data is still a lot of bytes; stream it in the background with rate limits.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Hash functions | Guava `Hashing.murmur3_128()`, `Hashing.consistentHash(hash, buckets)` (jump hash), zero-allocation-hashing (xxHash) |
| Ring in your own code | `TreeMap<Long, Node>` with `ceilingEntry` (as here) |
| Caches | Redis Cluster (hash slots, handled by Lettuce/Jedis cluster clients), Spymemcached / XMemcached (ketama), Hazelcast (partition table) |
| Databases | Cassandra/ScyllaDB tokens (DataStax Java driver is token-aware: it sends a request straight to a replica) |
| Load balancing | Envoy `RING_HASH` / `MAGLEV` with `hash_policy` (header, cookie, source IP); NGINX `hash $key consistent`; HAProxy `hash-type consistent`, `hash-balance-factor` |
| Spring Cloud | Custom `ReactorServiceInstanceLoadBalancer` that hashes a request header for affinity |

## 12. Design Checklist

- [ ] Placement function chosen for how membership changes (arbitrary nodes → ring/rendezvous/Maglev; numbered shards → jump/slots)
- [ ] Enough virtual nodes for acceptable imbalance; good 64-bit hash
- [ ] One source of truth for membership; all clients converge on the same view
- [ ] Replicas on distinct physical nodes and failure domains
- [ ] Hot-key strategy (replication, local cache, bounded loads)
- [ ] Rebalancing is throttled and observable
- [ ] Miss-storm impact of a node failure estimated (1/N of keys → DB load)

## 13. Code Examples

| Class | Scenario |
|---|---|
| [`Hashing`](src/main/java/com/sysdesign/hashing/Hashing.java) | 64-bit FNV-1a + Murmur finalizer |
| [`ModuloRouter`](src/main/java/com/sysdesign/hashing/ModuloRouter.java) | `hash mod N` baseline |
| [`ConsistentHashRing`](src/main/java/com/sysdesign/hashing/ConsistentHashRing.java) | Ring with virtual nodes, weights, removal, preference lists |
| [`BoundedLoadRing`](src/main/java/com/sysdesign/hashing/BoundedLoadRing.java) | Consistent hashing with bounded loads |
| [`RendezvousHashing`](src/main/java/com/sysdesign/hashing/RendezvousHashing.java) | Highest random weight |
| [`JumpHash`](src/main/java/com/sysdesign/hashing/JumpHash.java) | Google's jump consistent hash |

### Run it

From `03-load-balancing-and-proxies/`:

```bash
mvn test -pl consistent-hashing
java -cp consistent-hashing/target/classes com.sysdesign.hashing.HashingDemo
```

---

## 14. Interview Questions

1. **Why not `hash(key) % N`?**
   Changing N remaps almost every key (80% going from 4 to 5), causing cache miss storms or massive data movement.

2. **How does consistent hashing work?**
   Nodes and keys hash onto a ring, and a key belongs to the next node clockwise. Membership changes only move the keys in the affected arcs, about 1/N.

3. **What are virtual nodes and why use them?**
   Many ring positions per physical node. They even out load, spread a failed node's keys across all survivors, and allow weights for heterogeneous machines.

4. **How do you replicate data on a ring?**
   Store each key on the next N distinct physical nodes clockwise (the preference list), ideally across racks or zones, with quorum reads and writes. Hinted handoff covers temporarily down nodes.

5. **Does consistent hashing solve hot keys?**
   No. It balances keys, not request volume. Use key replication or salting, local caches, or bounded loads.

6. **Consistent hashing vs Redis Cluster hash slots?**
   Redis uses 16,384 fixed slots (CRC16 mod 16384) assigned to nodes in a table. Rebalancing moves whole slots explicitly. It is simpler to reason about, but needs cluster metadata, which clients cache and refresh on `MOVED` redirects.

7. **What are rendezvous and jump hashing, and when would you use them?**
   Rendezvous: score each node per key and take the highest. No ring, O(N) lookups, good for small N. Jump: O(1) memory, perfect balance, but only for numbered buckets that grow or shrink at the end.

8. **How do you design a distributed cache that scales without a miss storm?**
   Consistent hashing with virtual nodes in the client (or slots), membership from discovery, add nodes one at a time, optionally warm the new node, and protect the database with request coalescing and rate limits.

9. **What is consistent hashing with bounded loads?**
   A cap of c × average load per node. Overflow goes to the next node clockwise with room, which bounds imbalance while keeping most keys in place.

10. **Where have you seen consistent hashing in real systems?**
    Dynamo/DynamoDB partitioning, Cassandra tokens, Memcached ketama clients, Envoy ring hash and Maglev load balancing, CDNs selecting cache servers, Discord's and Akka's sharding.

---

## 15. References

- David Karger et al., *Consistent Hashing and Random Trees* (STOC 1997)
- DeCandia et al., *Dynamo: Amazon's Highly Available Key-value Store* (SOSP 2007)
- John Lamping, Eric Veach, *A Fast, Minimal Memory, Consistent Hash Algorithm* (jump hash, 2014)
- Mirrokni, Thorup, Zadimoghaddam, *Consistent Hashing with Bounded Loads* (2016); Vimeo engineering blog on its use
- Eisenbud et al., *Maglev: A Fast and Reliable Software Network Load Balancer* (NSDI 2016)
- Thaler and Ravishankar, *A Name-Based Mapping Scheme for Rendezvous* (HRW hashing)
- Redis docs, *Redis cluster specification* (hash slots)
