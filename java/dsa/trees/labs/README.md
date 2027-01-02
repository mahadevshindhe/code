# Labs

| Folder | Contents |
|---|---|
| `src/starter` | Your workspace. Every method to write throws `TODO` |
| `src/solution` | A complete solution for each lab |
| `src/test` | Tests shared by both. Most compare with a JDK class or a brute-force answer on random data |

How to use a lab:

1. Read the matching guide, then open the starter class. The comments state the task and the target complexity.
2. Write the code. Add any private helpers you like.
3. Run its test: `mvn -q test -Pstarter "-Dtest=Lab04AvlTreeTest"`.
4. Compare with the solution, then do the experiment below.

Without `-Pstarter`, the tests run against the solutions. In your IDE, turn on the `starter` Maven profile so that it uses your folder. A test that runs longer than 20 seconds fails, which usually means an endless loop. Methods marked "Given" are used by the tests; leave them as they are.

## Progress

| Done | Lab | Level | Solution | Experiment |
|---|---|---|---|---|
| [ ] | [01 Traversals](src/starter/java/com/trees/labs/Lab01Traversals.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab01Traversals.java) | In `postorder`, swap the two pushes. What order do you get now? |
| [ ] | [02 Binary Search Tree](src/starter/java/com/trees/labs/Lab02BinarySearchTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab02BinarySearchTree.java) | Insert 1 to 100,000 in order. What happens, and what would fix it? |
| [ ] | [03 Tree Algorithms](src/starter/java/com/trees/labs/Lab03TreeAlgorithms.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab03TreeAlgorithms.java) | Remove the null markers from `serialize`. Find two trees with the same text |
| [ ] | [04 Avl Tree](src/starter/java/com/trees/labs/Lab04AvlTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab04AvlTree.java) | Remove the left-right case in `rebalance`. Which rule breaks first? |
| [ ] | [05 Red Black Tree](src/starter/java/com/trees/labs/Lab05RedBlackTree.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab05RedBlackTree.java) | Count rotations for 100,000 sorted inserts here and in lab 04 |
| [ ] | [06 Implicit Treap](src/starter/java/com/trees/labs/Lab06ImplicitTreap.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab06ImplicitTreap.java) | Skip `push` in `merge`. Which operations still work? |
| [ ] | [07 Splay Tree](src/starter/java/com/trees/labs/Lab07SplayTree.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab07SplayTree.java) | Time a million lookups where 90% go to 10 keys, here and in `TreeSet` |
| [ ] | [08 Skip List](src/starter/java/com/trees/labs/Lab08SkipList.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab08SkipList.java) | Raise a level with probability 1/4 instead of 1/2. What happens to memory and speed? |
| [ ] | [09 Fenwick Tree](src/starter/java/com/trees/labs/Lab09FenwickTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab09FenwickTree.java) | Add range add with point read, using differences |
| [ ] | [10 Lazy Segment Tree](src/starter/java/com/trees/labs/Lab10LazySegmentTree.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab10LazySegmentTree.java) | Add a range assign. In what order must the two kinds of notes be applied? |
| [ ] | [11 Sparse Table](src/starter/java/com/trees/labs/Lab11SparseTable.java) | Easy | [Open](src/solution/java/com/trees/labs/Lab11SparseTable.java) | Change `min` to sum. Why are the results wrong? |
| [ ] | [12 Interval Tree](src/starter/java/com/trees/labs/Lab12IntervalTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab12IntervalTree.java) | Remove the `maxEnd` check and count visited nodes |
| [ ] | [13 Trie](src/starter/java/com/trees/labs/Lab13Trie.java) | Easy | [Open](src/solution/java/com/trees/labs/Lab13Trie.java) | Store the top 3 words on each node, so that `autocomplete` needs no walk |
| [ ] | [14 Radix Tree](src/starter/java/com/trees/labs/Lab14RadixTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab14RadixTree.java) | Load 10,000 URLs here and in lab 13 and compare node counts |
| [ ] | [15 Suffix Array](src/starter/java/com/trees/labs/Lab15SuffixArray.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab15SuffixArray.java) | Compare the build with sorting `text.substring(i)` directly, on a text of 5,000 equal characters |
| [ ] | [16 BTree](src/starter/java/com/trees/labs/Lab16BTree.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab16BTree.java) | Print the height for 1 million keys with t = 2, 16 and 256 |
| [ ] | [17 BPlus Tree](src/starter/java/com/trees/labs/Lab17BPlusTree.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab17BPlusTree.java) | Insert sorted keys, then random keys, and compare how full the leaves are |
| [ ] | [18 Lsm Tree](src/starter/java/com/trees/labs/Lab18LsmTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab18LsmTree.java) | Add a Bloom filter per run with a `BitSet`, and count the runs it skips |
| [ ] | [19 Kd Tree](src/starter/java/com/trees/labs/Lab19KdTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab19KdTree.java) | Count visited nodes in `nearest` for 1,000 and 1,000,000 points |
| [ ] | [20 Quad Tree](src/starter/java/com/trees/labs/Lab20QuadTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab20QuadTree.java) | Remove the `size > 1` check and add 5 equal points |
| [ ] | [21 Merkle Tree](src/starter/java/com/trees/labs/Lab21MerkleTree.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab21MerkleTree.java) | Duplicate the last node on odd levels. Which test catches the forgery? |
| [ ] | [22 Persistent Segment Tree](src/starter/java/com/trees/labs/Lab22PersistentSegmentTree.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab22PersistentSegmentTree.java) | Count created nodes and compare with n full copies |
| [ ] | [23 Binary Lifting](src/starter/java/com/trees/labs/Lab23BinaryLifting.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab23BinaryLifting.java) | Store the largest edge weight for each jump, to get the heaviest edge on a path |
| [ ] | [24 Heavy Light](src/starter/java/com/trees/labs/Lab24HeavyLight.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab24HeavyLight.java) | Swap the Fenwick tree for lab 10 and add "add to every vertex on a path" |
| [ ] | [25 Centroid Decomposition](src/starter/java/com/trees/labs/Lab25CentroidDecomposition.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab25CentroidDecomposition.java) | Always pick the first vertex instead of the centroid, and time the long chain |
| [ ] | [26 Tree Dp](src/starter/java/com/trees/labs/Lab26TreeDp.java) | Medium | [Open](src/solution/java/com/trees/labs/Lab26TreeDp.java) | In `heightFromEveryRoot`, keep only the longest path. Which vertices go wrong? |
| [ ] | [27 Snapshot Map](src/starter/java/com/trees/labs/Lab27SnapshotMap.java) | Hard | [Open](src/solution/java/com/trees/labs/Lab27SnapshotMap.java) | Replace `updateAndGet` with `get` followed by `set`. How many writes are lost? |

Random tests use fixed seeds, so a failure repeats until you fix it. Labs 06, 08 and 27 also use random priorities or heights inside the structure, so there the internal shape changes from run to run.
