# Storage trees

In memory you count comparisons. On disk you count **pages read**, and each one costs as much as a great many comparisons. So make nodes as wide as a page and the tree becomes very flat.

## The arithmetic

With 16 KB pages, and 14 bytes for a key and a child pointer, an inner page has about 1,170 children. If a leaf page holds 16 rows:

| Levels | Rows |
|---|---|
| 2 | 1,170 x 16, about 19 thousand |
| 3 | 1,170² x 16, about 22 million |
| 4 | 1,170³ x 16, about 26 billion |

Inner pages are nearly always cached, so a lookup costs one or two real reads. A balanced binary tree over 22 million rows has about 25 levels.

**Consequence:** wide keys reduce the fan-out. In engines where secondary indexes store the primary key (InnoDB), a wide primary key makes every index larger.

## B-tree

With minimum degree t, a node holds t-1 to 2t-1 keys, and all leaves are at the same depth.

- **Insert:** add to a leaf. A full node splits and its middle key moves up. The tree grows at the **root**, so leaves stay level.
- **Delete:** if a node gets too small, borrow a key from a sibling through the parent, or merge with it.

## B+ tree

What databases and file systems usually mean by "B-tree".

```
                 [ 30 | 60 ]                     inner: keys only route
               /      |      \
  [10 20] ---> [30 40 50] ---> [60 70]           leaves: all the data, linked
```

| | B-tree | B+ tree |
|---|---|---|
| Values | In every node | Leaves only |
| Fan-out | Lower | Higher, so flatter |
| Range scan | Up and down the tree | Walk along the leaves |
| Leaf split | Middle key moves up | Middle key is **copied** up |

### What an architect should know

- **Random keys hurt.** Random UUIDs insert all over the tree: many dirty pages, many splits, pages left partly empty. Time-ordered ids (UUIDv7, sequences) go to the right edge.
- **But one hot edge is a contention point** when many writers insert increasing keys. In a distributed, range-partitioned store, it is a hot partition.
- **Clustered index:** the table is the B+ tree of the primary key (InnoDB). Secondary lookups then descend two trees unless the index covers the query.
- **Leftmost prefix:** an index on (a, b, c) is sorted by a first, so it serves a, or a and b, but not b alone. Put equality columns before the range column.
- **Concurrency:** Lehman and Yao's B-link tree adds right-links so that readers cope with a split in progress. PostgreSQL's nbtree builds on it.
- **Deletes are lazy** in many engines. They mark entries dead and clean up later, so indexes bloat.

## LSM tree

Turns random writes into sequential ones.

```
write -> log + memtable (sorted, in memory)
                 | flush when full
                 v
         runs (sorted, immutable files)   newest ... oldest
                 | compaction
                 v
         fewer, larger runs
```

- **Read:** memtable, then runs from newest to oldest. A **Bloom filter** per run skips files that cannot hold the key.
- **Delete:** write a **tombstone**. It can be dropped only when no older run can still hold the key. Dropping it early brings deleted data back.
- **Range scan:** merge all runs; Bloom filters do not help.

| Compaction | Write cost | Read cost | Space | Fits |
|---|---|---|---|---|
| Size-tiered | Lower | More runs to check | Up to about double while merging | Write-heavy |
| Leveled | Higher | Few runs | Small overhead | Read-heavy, many updates |
| Time-window | Low | Good for recent data | Drops whole files on expiry | Time series |

## B+ tree or LSM?

You can have low cost for two of reads, updates and space, not all three (the RUM conjecture).

| | B+ tree | LSM |
|---|---|---|
| Point read | One path, predictable | Several runs, filters help |
| Range scan | Excellent | Good |
| Write | Random page writes | Sequential, high throughput |
| Latency | Steady | Can spike when compaction falls behind |
| Compression | Limited by fixed pages | Good |
| Examples | PostgreSQL, InnoDB, SQL Server | RocksDB, Cassandra, HBase |

Start with the B+ tree that comes with your relational database. Move to an LSM store when sustained write volume is the measured bottleneck, and budget disk and I/O for compaction.

Labs: [16 BTree](../labs/src/starter/java/com/trees/labs/Lab16BTree.java), [17 BPlus Tree](../labs/src/starter/java/com/trees/labs/Lab17BPlusTree.java), [18 Lsm Tree](../labs/src/starter/java/com/trees/labs/Lab18LsmTree.java)
