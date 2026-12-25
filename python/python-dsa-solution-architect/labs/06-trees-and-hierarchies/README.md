# Level 6: trees and hierarchies

| Module | Cost | Use when | Avoid when |
|---|---|---|---|
| `binary-trees/binary_search_tree.py` | O(height), O(n) worst | Learning, or random insert order | Input may be sorted |
| `balanced-trees/avl_tree.py` | O(log n) guaranteed | In-memory ordered data | Data lives on disk |
| `heaps/heaps.py` | Push and pop O(log n), peek O(1) | Priorities, top-k, timers | You need search or full order |
| `tries/trie.py` | O(key length) | Prefix queries, longest-prefix routing | Memory is tight |
| `b-trees/b_tree.py` | O(log_t n) page reads | Indexes on block storage | Small in-memory sets |
| `b-trees/bplus_tree.py` | Same, with sequential scans | Range queries | Pure key lookups (hash index) |

**B+ tree or LSM tree.** B+ trees update pages in place: predictable reads, random writes. LSM
trees (Cassandra, RocksDB) buffer and merge sorted runs: fast writes, but reads check several runs
(with Bloom filters to skip some) and compaction competes for I/O.

**Operational notes.** Random keys such as UUIDv4 spread B+ tree inserts over every leaf, which
hurts the page cache; time-ordered keys (UUIDv7) keep them at the right edge.

**Enterprise scenario.** An API gateway routes `/api/orders/7` with a trie's longest-prefix match,
independent of how many routes exist.

## Exercises (`exercises/tree_solutions.py`)

1. Validate a BST. Comparing each node only with its children is not enough; find out why.
2. Find the lowest common ancestor in a BST without storing paths.
3. Maintain the median of a stream with O(log n) work per value.
