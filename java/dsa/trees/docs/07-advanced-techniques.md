# Advanced techniques

Ways to answer harder questions on trees, usually by reducing them to something from the earlier pages.

| The question | Technique |
|---|---|
| Anything about subtrees | Euler tour and a range structure |
| Path queries, with updates | Heavy-light decomposition |
| Count or find paths with a property, across the whole tree | Centroid decomposition |
| Best selection under parent-child rules | Tree DP |
| The same answer for every possible root | Rerooting |
| Query an old version, undo, or snapshot | Persistent tree |
| The tree itself changes: link and cut edges | Link-cut tree |

## Euler tour

Number the nodes in DFS order. A subtree becomes the contiguous range `start[v] .. start[v] + size[v] - 1`, so "add to a subtree" and "sum of a subtree" become range operations on a Fenwick or segment tree. Good for org charts and category trees that seldom move.

## Heavy-light decomposition

Each node's **heavy child** is the one with the largest subtree. Heavy edges form chains.

```
        0                    chains: 0-1-3-6, 4, 2-5
       / \                   going up a light edge at least doubles the subtree,
      1   2                  so any path crosses O(log n) chains
     / \   \
    3   4   5
    |
    6
```

Lay each chain out contiguously in one array. A path query becomes O(log n) range queries: O(log² n) in total. If subtrees are contiguous too, the same array also answers subtree queries.

To query a path, always lift the endpoint whose **chain top** is deeper, not the deeper endpoint.

## Centroid decomposition

A **centroid** is a node whose removal leaves parts of at most n/2 nodes. Every tree has one.

1. Find the centroid.
2. Handle all paths that pass through it.
3. Remove it and repeat in each part.

There are O(log n) rounds, each O(n) or O(n log n). When counting pairs through the centroid, subtract the pairs whose ends are in the **same** part: their path does not pass through the centroid.

## Tree DP

Process children before parents, and keep one value per state.

```java
taken[v]   = weight[v] + sum of skipped[child]
skipped[v] = sum of max(taken[child], skipped[child])
```

That is the maximum weight independent set, which is NP-hard on general graphs and O(n) on a tree. For choosing up to k nodes (tree knapsack), merging children costs O(n k) in total.

## Rerooting

Computing an answer for each root separately takes O(n²). Two passes take O(n):

1. **Up:** the answer for root 0, children first.
2. **Down:** move the root from parent to child and adjust.

For the sum of distances, moving the root to child `v` brings `size[v]` nodes one step closer and pushes `n - size[v]` one step away: `sum[v] = sum[parent] + n - 2 * size[v]`.

If the operation cannot be undone, such as max, keep the **two best** values from different children, so that you can leave out the child you are moving to.

## Persistent trees

Never change a node. Copy the path from the root to the change and share the rest.

```
   old root      new root          change B:
      A             A'             copy B and its ancestor A
     / \           / \             share C
    B   \         B'  \
         \             \
          +----- C -----+
```

Each update costs O(log n) new nodes, and **every old version stays valid**.

| Use | How |
|---|---|
| K-th smallest in a range | One segment tree version per prefix; subtract two versions |
| Snapshots without locks | Readers hold an old root. See the [architect guide](08-architect-guide.md) |
| Undo, time travel | Keep old roots |
| Copy-on-write storage | LMDB, Btrfs and ZFS update pages this way |

Do not store parent pointers: changing one would force you to copy the whole tree. In Java, old versions are freed by the garbage collector once nobody holds their root.

## Worth knowing by name

| Structure | For |
|---|---|
| Link-cut tree | Path queries while edges are added and removed, O(log n) amortised |
| Cartesian tree | Heap by value, inorder by position, built in O(n). Links range minimum to LCA |
| Van Emde Boas tree | Successor queries on integers in O(log log U) |
| Finger tree | Persistent sequence with cheap access at both ends |
| Scapegoat tree | Rebuilds unbalanced subtrees, no balance data per node |
| DSU on tree (small to large) | Offline questions about every subtree in O(n log n) |

Labs: [22 Persistent Segment Tree](../labs/src/starter/java/com/trees/labs/Lab22PersistentSegmentTree.java), [24 Heavy Light](../labs/src/starter/java/com/trees/labs/Lab24HeavyLight.java), [25 Centroid Decomposition](../labs/src/starter/java/com/trees/labs/Lab25CentroidDecomposition.java), [26 Tree Dp](../labs/src/starter/java/com/trees/labs/Lab26TreeDp.java)
