# Architect guide

## Which tree?

| You need | Choose | In practice |
|---|---|---|
| Lookup by key, no order | No tree | `HashMap`, `ConcurrentHashMap` |
| Sorted map in memory | Red-black | `TreeMap` |
| The same, with many threads | Skip list | `ConcurrentSkipListMap` |
| Smallest or largest item only | Heap | `PriorityQueue` |
| Sorted data that rarely changes | Sorted array | `List.sort`, `Collections.binarySearch` |
| Rank, percentile, leaderboard | Order-statistic tree, Fenwick tree | Redis sorted set |
| Totals over ranges that change | Fenwick, then segment tree | |
| Overlapping bookings | Interval tree | PostgreSQL range type and exclusion constraint |
| Prefix search, routing | Trie, radix tree | Lucene, your HTTP router |
| Rows on disk, reads and ranges | B+ tree | Any relational database |
| Very high write volume | LSM tree | RocksDB, Cassandra |
| Near me, inside an area | R-tree, or cell ids | PostGIS, H3, S2 |
| Verify or compare replicas | Merkle tree | |
| Consistent snapshots | Persistent tree | Lab 27 |

## Decision guide

```
Does order, range or prefix matter?      no  -> hash table
Does it fit in memory?                   no  -> B+ tree, or LSM if writes dominate
Does it change after loading?            no  -> sorted array or sparse table
Is it shared between threads?            yes -> skip list, or immutable tree + atomic root
Otherwise                                    -> TreeMap, until a profiler disagrees
```

## Memory and cache

Big O hides the largest cost in memory trees: each step to a child is likely a **cache miss**, roughly 100 ns when it goes to main memory, against about 1 ns for a hit in the first-level cache.

Typical sizes on 64-bit HotSpot with compressed references and default headers, without the key and value objects:

| Structure | Bytes per entry |
|---|---|
| `TreeMap.Entry` | 40 |
| `HashMap.Node` | 32, plus the table slot |
| `HashMap` tree bin node | 56 |
| Sorted `long[]` | 8 |

An `Integer` key adds 16 more. Ten million `TreeMap` entries cost about 400 MB before any key or value. Measure your own JVM with [JOL](https://github.com/openjdk/jol): heaps above about 32 GB lose compressed references, and compact object headers in recent JDKs shrink every object.

To reduce it:

- **Use arrays instead of nodes.** Fenwick and segment trees already do.
- **Use wide nodes.** A B-tree with 16 to 64 keys per node often beats a binary tree in memory too, because one miss brings several keys.
- **Use primitives.** `long[]` instead of `List<Long>`.
- Remember the garbage collector: millions of small linked objects must all be traced.

## Concurrency

Rotations touch several nodes near the top, so fine-grained locking of a balanced tree is hard.

| Approach | Readers | Writers | Use when |
|---|---|---|---|
| One lock | Block | Block | Low contention. Start here |
| `ReadWriteLock` | Share | Block all | Long reads, rare writes |
| `ConcurrentSkipListMap` | Never block | Lock-free | General concurrent sorted map |
| Immutable tree, `AtomicReference` root | Never block, and see one consistent version | Retry on conflict | Snapshots, read-heavy data |
| Single writer thread | Read a published version | No contention | Event-driven designs |

Traps:

- `TreeMap` under concurrent writes can lose entries or **loop forever**, because broken links can form a cycle. Unsynchronized reads alongside a writer are unsafe too.
- `ConcurrentSkipListMap` iterators are weakly consistent, and its `size()` is only an estimate while others write.
- `check then put` is not atomic on any concurrent map. Use `putIfAbsent`, `compute` or `merge`.
- A splay tree changes on reads, so a read lock is not enough.
- With an atomic root, every writer competes for one reference. Many writers waste work on retries; partition by key range.

## Hierarchies in a relational database

| Model | Read a subtree | Move a subtree | Use when |
|---|---|---|---|
| Adjacency list (`parent_id`) | Recursive CTE | Update one row | Default |
| Materialized path (`/1/4/9`) | Prefix scan | Rewrite all descendants | Read-heavy, breadcrumbs |
| Nested sets (left, right) | Range scan | Renumber much of the table | Almost never written |
| Closure table | One join | Delete and insert many rows | Many ancestor queries |

Protect recursive queries against cycles and limit the depth. In JPA, loading a tree through a lazy `children` collection runs one query per node; load all rows at once and link them in memory.

## Interview questions

Answer before you open.

<details><summary>Why does TreeMap use red-black and not AVL?</summary>

Red-black needs at most 3 rotations per delete where AVL may need O(log n), for a tree that can be somewhat taller. That is a good trade for a general-purpose map. AVL would be slightly better for lookups only.

</details>

<details><summary>Why do databases use B+ trees and not red-black trees?</summary>

The cost is page reads. About 1,000 children per node gives 3 or 4 levels for millions of rows, compared with 25 or more. Linked leaves also make range scans sequential.

</details>

<details><summary>Why does HashMap turn bins into trees, and when does that not help?</summary>

To limit lookups among colliding keys to O(log n), including deliberate collisions. If keys have the same hash and are not `Comparable`, the tree has no order to search by and lookup degrades to scanning.

</details>

<details><summary>Our inserts slowed down after we switched the primary key to random UUIDs. Why?</summary>

Inserts now land on random leaf pages. The working set no longer fits in the cache, pages split and stay partly empty, and every secondary index carries the larger key. Use UUIDv7 or a sequence, and keep the random id as a separate column if you need one in public.

</details>

<details><summary>Design a live leaderboard for 10 million players.</summary>

You need update score, top k, and the rank of one player. A Redis sorted set (skip list plus hash) does all three in O(log n). If it outgrows one node, partition by score range and keep a count per partition: rank is the sum of the higher partitions plus the local rank. For bounded scores, a Fenwick tree over score buckets is smaller still. Ask whether exact rank matters beyond the top few thousand; it often does not.

</details>

<details><summary>How do you give readers a consistent view while writers keep going?</summary>

Immutable nodes and an atomic root. A writer copies O(log n) nodes and swaps the root with compare-and-set; a reader takes the root once. This is the idea behind MVCC and copy-on-write storage. The cost is allocation and retries between writers.

</details>

<details><summary>A deleted record came back in our LSM-based store. What happened?</summary>

The tombstone was removed while an older copy survived, either in a run that was not part of the compaction or on a replica that was down longer than the tombstone's grace period and was then repaired. Run repair more often than the grace period, and drop tombstones only when no older data can remain.

</details>

<details><summary>Two replicas hold a billion keys each. How do you find the differences cheaply?</summary>

Build a Merkle tree over the same key ranges on both sides and compare from the root, going down only where hashes differ. Data exchanged depends on the number of differences. Maintain the tree as you write, or the scan to build it will dominate.

</details>

<details><summary>When would you not use a tree?</summary>

If you need only equality, use a hash table. If the data is static, use a sorted array. If you need only the extreme element, use a heap. If n is small, a scan over an array wins.

</details>

Lab: [27 Snapshot Map](../labs/src/starter/java/com/trees/labs/Lab27SnapshotMap.java)
