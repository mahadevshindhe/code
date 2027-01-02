# Balanced trees

All of them keep a BST's height at O(log n). They differ in **how strict the rule is** and **who pays for it**: reads, writes or memory.

## Rotation

The one move they nearly all share. It changes heights and keeps the sorted order.

```
      y          rotate right         x
     / \        ------------->       / \
    x   C                           A   y
   / \          <-------------         / \
  A   B          rotate left          B   C
```

## Comparison

| | Rule | Worst height | Extra data per node | Strong at |
|---|---|---|---|---|
| AVL | Child heights differ by at most 1 | 1.44 log n | Height | Read-heavy data |
| Red-black | No two reds in a row, equal black height | 2 log n | 1 bit | Mixed reads and writes |
| Treap | Random priorities form a heap | O(log n) expected | Priority | Split and merge, simple code |
| Splay | None; each access moves to the root | n, but O(log n) amortised | None | Skewed access |
| Skip list | Random tower heights | O(log n) expected | About 2 links on average | Concurrency |

## AVL

After each insert or delete, walk back up and fix any node whose children differ by 2.

| Case | Shape | Fix |
|---|---|---|
| Left-left | Left child is left-heavy or even | Rotate right |
| Left-right | Left child is right-heavy | Rotate the child left, then the node right |
| Right-right, right-left | Mirror images | Mirror images |

An insert needs at most one single or double rotation. A delete may need O(log n).

**Order statistics.** Store the subtree size in each node and you get `rank(key)` and `select(i)` in O(log n): leaderboards, percentiles, "page 500 of a sorted list". `TreeMap` cannot do this: `headMap(key).size()` walks the entries.

## Red-black

1. Every node is red or black, and the root is black.
2. A red node has no red child.
3. Every path from a node down to null passes the same number of black nodes.

Rules 2 and 3 mean the longest path is at most twice the shortest.

**See it as a 2-3-4 tree.** Glue each red node to its black parent and you get a [B-tree](05-storage-trees.md) node with 1 to 3 keys. Recolouring is a node split. Rotation only picks which key is on top.

```
     B               [ A  B  C ]
   /   \      ==    /   |  |   \
 A(red) C(red)
```

Insert fixes at most 2 rotations, delete at most 3; the rest is recolouring. That is cheaper to write than AVL, which is why standard libraries choose it.

Lab 05 uses Sedgewick's left-leaning variant because it fits on a page. It does more rotations than the classic version, so read `TreeMap.fixAfterInsertion` in the JDK source afterwards.

### In the JDK

| Class | Use of the tree |
|---|---|
| `TreeMap`, `TreeSet` | Classic red-black tree with parent pointers |
| `HashMap` | A bin with more than 8 entries becomes a red-black tree if the table has at least 64 slots, and goes back to a list at 6. This limits the damage of colliding keys to O(log n), **if the keys are `Comparable`** |
| `ConcurrentHashMap` | The same, with its own locking for bins |
| `ConcurrentSkipListMap` | A skip list, not a tree |

## Treap

A BST by key and a heap by random priority. The shape is the same as inserting the keys in random order, so sorted input is harmless.

Everything follows from two operations: `split(tree, key)` and `merge(a, b)`.

**Implicit treap:** drop the key and use the position, computed from subtree sizes. You get a list with O(log n) insert, delete, cut, paste and range reverse. Reversal is lazy: flip a flag at the subtree root and push it down when you next pass.

## Splay tree

Moves each accessed key to the root with double rotations. Recently used keys stay near the top, like a cache. The cost: **reads write**, so concurrent readers need an exclusive lock, and one operation can take O(n).

## Skip list

Sorted linked lists in levels, each holding about half the nodes of the level below.

```
level 2:  head ------------> 20 ----------------> null
level 1:  head ----> 10 ---> 20 --------> 40 ---> null
level 0:  head -> 5 -> 10 -> 20 -> 30 --> 40 ---> null
```

An insert changes a few neighbouring links and never restructures the whole, which suits compare-and-set. That is why Java has `ConcurrentSkipListMap` and no `ConcurrentTreeMap`.

## Common mistakes

- Updating the new top before the old one after a rotation. The old top is now the child, so it goes first.
- Mutating a key, or the fields its comparator reads, while it is in a tree.
- A comparator that is inconsistent with `equals`. `TreeSet` decides equality by `compareTo`, so `new BigDecimal("1.0")` and `new BigDecimal("1.00")` are one element there and two in a `HashSet`.
- `(a, b) -> a - b` as a comparator. It overflows; use `Integer.compare`.

Labs: [04 Avl Tree](../labs/src/starter/java/com/trees/labs/Lab04AvlTree.java), [05 Red Black Tree](../labs/src/starter/java/com/trees/labs/Lab05RedBlackTree.java), [06 Implicit Treap](../labs/src/starter/java/com/trees/labs/Lab06ImplicitTreap.java), [07 Splay Tree](../labs/src/starter/java/com/trees/labs/Lab07SplayTree.java), [08 Skip List](../labs/src/starter/java/com/trees/labs/Lab08SkipList.java)
