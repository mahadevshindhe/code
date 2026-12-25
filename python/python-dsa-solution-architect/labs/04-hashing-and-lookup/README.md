# Level 4: hashing and lookup

| Module | Cost | Use when | Avoid when |
|---|---|---|---|
| `hash-tables/hash_tables.py` | O(1) expected, O(n) worst | Lookup by exact key | You need order or ranges |
| `hash-tables/stable_hash.py` | O(len) | Placement must agree across machines | A plain in-process dict will do |
| `bloom-filters/bloom_filter.py` | O(k), about 9.6 bits per item at 1% | Skipping expensive negative lookups | You must delete, or cannot confirm hits |
| `consistent-hashing/hash_ring.py` | O(log(N x vnodes)) | Nodes come and go | The node set is fixed |

**Chaining or open addressing.** Chaining degrades gently and deletes simply. Linear probing is
cache-friendly but clusters, and needs tombstones, which must be cleaned up or probes keep
getting longer.

**Operational notes.**
- Built-in `hash(str)` is salted per process; using it to pick a shard scatters data after each
  restart.
- Attackers can craft collisions, so internet-facing tables need a keyed hash.
- A ring balances keys, not traffic. A single hot key still overloads its node.
- An overfull Bloom filter fails quietly: its false-positive rate climbs. Monitor the item count.

**Enterprise scenario.** Growing a cache from 4 to 5 nodes moves about 20% of keys with a ring
and about 80% with `hash % N`. The difference is whether the database survives the change.

## Exercises (`exercises/hashing_solutions.py`)

1. Find two values that add to a target in one pass.
2. Group words that are anagrams.
3. Find the longest run of consecutive integers in O(n), without sorting.
