# Spatial and integrity trees

## Spatial trees

A B+ tree sorts by one dimension. For "within this box" or "nearest to me" you need to prune in all of them.

| | Splits | Good for | Weak at |
|---|---|---|---|
| k-d tree | Points, alternating x and y at the median | Nearest neighbour in memory, few dimensions, fixed data | Inserts unbalance it |
| Quadtree | Space, into 4 equal squares (octree: 8 cubes) | Moving objects, maps, collision detection | Clusters make it deep |
| R-tree | Objects, grouped into bounding boxes | Shapes and boxes on disk, databases | Boxes overlap, so a search may follow several paths |
| Geohash, S2, H3 | Space, into numbered cells | Ordinary B+ tree or key-value stores, sharding | Neighbours can have very different codes at cell borders |

### k-d tree

```
   x = 5 splits left and right          (5,4)
   y splits each half, and so on       /     \
                                   (2,3)     (8,1)
```

**Nearest neighbour:** go down the side that contains the target, then return. Visit the other side **only if the splitting line is closer than the best point so far**. Average O(log n) for evenly spread points, worst O(n).

Pruning stops working in high dimensions, where nearly everything is equally far away; above roughly 20 dimensions a scan is often as fast. For embeddings, use approximate indexes such as HNSW.

### Quadtree

A square splits into four once it holds more than its capacity. Set a **minimum cell size**. Otherwise, a handful of points at the same position splits forever.

### R-tree

A B-tree for rectangles: wide nodes, all leaves level, and each entry is a bounding box around its subtree.

- **Search:** follow every child whose box meets the query.
- **Insert:** choose the child whose box grows the least; split an overfull node so that the two boxes overlap as little as possible.
- **R\*-tree** reinserts some entries instead of splitting at once, which gives tighter boxes. **STR** bulk-loads sorted data into nearly full nodes.

PostGIS builds R-tree-style indexes on GiST. The index finds candidates by box, and the exact geometry is checked afterwards. There is no lab: in practice you use the one in your database.

### For a "drivers near me" service

Positions change every few seconds, so cheap updates matter most. Map each position to a cell id, keep a set of drivers per cell, and query the cell and its neighbours. That is simpler to shard than a tree and easy to expire.

## Merkle tree

Each leaf is the hash of a block, and each parent is the hash of its children. The root identifies the whole content.

```
            root = H(h12 + h34)
           /                   \
     h12 = H(h1 + h2)     h34 = H(h3 + h4)
      /      \             /      \
    h1        h2         h3        h4
    |         |          |         |
    A         B          C         D       proof for C: h4, h12
```

| Operation | Cost |
|---|---|
| Prove that a block belongs | O(log n) hashes, without the other blocks |
| Find d different blocks between two replicas | About O(d log n) comparisons |
| Change one block | O(log n) hashes |

**Used by:** Git (a DAG of hashes), Certificate Transparency logs, blockchains, and replica repair in Cassandra and Dynamo-style stores.

### Getting it right

- **Hash leaves and inner nodes differently**, for example with prefixes 0 and 1. Otherwise an inner node can be presented as a leaf (second-preimage attack).
- **Do not duplicate the last node** to fill an odd level. `[a, b, c]` and `[a, b, c, c]` would then share a root, which was a real Bitcoin vulnerability (CVE-2012-2459).
- **Get the root from a trusted source.** A proof is worth only as much as the root you check it against.
- For replica comparison, both sides must split the data into the same ranges.

Labs: [19 Kd Tree](../labs/src/starter/java/com/trees/labs/Lab19KdTree.java), [20 Quad Tree](../labs/src/starter/java/com/trees/labs/Lab20QuadTree.java), [21 Merkle Tree](../labs/src/starter/java/com/trees/labs/Lab21MerkleTree.java)
