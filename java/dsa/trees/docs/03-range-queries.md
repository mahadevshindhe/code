# Range queries

"Sum, minimum or count over positions `from..to`", many times over.

## Choose

| Structure | Updates | Query | Build | Works for |
|---|---|---|---|---|
| Prefix sums | None | O(1) | O(n) | Sums |
| Sparse table | None | O(1) | O(n log n) | Min, max, gcd (overlap must be harmless) |
| Fenwick tree | One position | O(log n) | O(n) | Sums and other operations you can undo |
| Segment tree | One position | O(log n) | O(n) | Any associative operation |
| Lazy segment tree | Whole range | O(log n) | O(n) | The same, if updates can be combined |
| Interval tree | Depends on the version | O(min(n, k log n)) | O(n log n) | "Which intervals overlap this one?" |

Take the first row that does the job. Fenwick is about 10 lines and one array; do not write a segment tree where it fits.

## Fenwick tree (binary indexed tree)

`tree[i]` holds the sum of the last `i & -i` values ending at `i`, counting from 1. `i & -i` is the lowest set bit.

```
index      1   2   3   4   5   6   7   8
covers     1  1-2  3  1-4  5  5-6  7  1-8

prefix(7) = tree[7] + tree[6] + tree[4]     drop the lowest bit: 7 -> 6 -> 4 -> 0
add at 5  -> tree[5], tree[6], tree[8]      add the lowest bit:  5 -> 6 -> 8
```

- **Range add, point read:** store differences. Add at `from`, subtract at `to + 1`, read a prefix sum.
- **Find by prefix sum:** descend by powers of two in O(log n). Useful for weighted random choice and percentiles over histogram buckets.
- **Two dimensions:** nest the loops for O(log² n).

## Segment tree

Each node covers a slice and stores the combined answer. The root covers everything.

```
              [0-7]
         [0-3]     [4-7]
       [0-1][2-3][4-5][6-7]       query 2..5 = [2-3] + [4-5]
```

A query touches at most about 4 log n nodes. To support a new operation, define **the value of a node, how to merge two, and the neutral value**. Richer nodes give richer answers: store (sum, best prefix, best suffix, best) to get the maximum subarray of any range.

### Lazy propagation

To update a range, stop at the nodes that are fully covered and leave a note for their children.

| Step | Does |
|---|---|
| `apply` | Updates this node's value **and** its note |
| `push` | Hands the note to both children before going below |
| `pull` | Recomputes this node from its children on the way back |

Mixing "add" and "assign" needs an order: an assignment wipes any earlier add, and a later add changes the assignment.

## Sparse table

Stores the minimum of every block of length 2^k. Any range is covered by two overlapping blocks. Counting a value twice does not matter for min, but it does for sums.

## Interval tree

A BST ordered by start, where each node also knows the largest end below it. Skip a subtree if that end is before your range; skip the right side if the starts are after it. Typical uses are calendars, booking conflicts and time-bounded pricing or permissions.

In a database, use what it has: PostgreSQL range types with a GiST index, and an exclusion constraint to reject overlaps even under concurrent writes.

## Related

| Structure | Adds |
|---|---|
| Persistent segment tree | Queries on old versions, k-th smallest in a range. See [advanced techniques](07-advanced-techniques.md) |
| Dynamic segment tree | Creates nodes on demand, for ranges up to 10⁹ or more |
| Merge sort tree, wavelet tree | Rank and count queries over ranges of values |
| Square-root decomposition | O(√n), very little code, useful when merging is awkward |

## Common mistakes

- `i & -i` with `i = 0`, which loops forever. Fenwick trees count from 1 inside.
- Sizing a recursive segment tree at `2n`. Use `4n`.
- Forgetting `push` in queries, not only in updates.
- `int` sums.

Labs: [09 Fenwick Tree](../labs/src/starter/java/com/trees/labs/Lab09FenwickTree.java), [10 Lazy Segment Tree](../labs/src/starter/java/com/trees/labs/Lab10LazySegmentTree.java), [11 Sparse Table](../labs/src/starter/java/com/trees/labs/Lab11SparseTable.java), [12 Interval Tree](../labs/src/starter/java/com/trees/labs/Lab12IntervalTree.java)
