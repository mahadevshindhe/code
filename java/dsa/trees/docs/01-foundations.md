# Foundations

A tree is a connected graph with no cycle. Pick a root, and every other node has exactly one parent. Almost every cost in this track is O(height), so the real question is always: **what keeps the height small?**

```
depth 0          8            height (levels) = 4
               /   \          leaves = 1, 4, 7, 13
depth 1       3     10
             / \      \
depth 2     1   6      14
               / \     /
depth 3       4   7  13
```

| Term | Meaning |
|---|---|
| Full | Every node has 0 or 2 children |
| Complete | All levels are full except the last, which fills from the left. Fits in an array (binary heap) |
| Perfect | All leaves at the same depth: 2^h - 1 nodes for h levels |
| Balanced | Height is O(log n). Each tree type defines its own rule |
| Degenerate | Every node has one child. A linked list with extra pointers |

## Traversals

| Order | Visits | Use it for |
|---|---|---|
| Preorder | node, left, right | Copying, serializing, printing a hierarchy |
| Inorder | left, node, right | Sorted output of a BST |
| Postorder | left, right, node | Anything a parent computes from its children: sizes, heights, deletes |
| Level order | top to bottom | Shortest depth, printing levels |

Recursion uses one stack frame per level. On a degenerate tree that ends in `StackOverflowError`, often somewhere above 10,000 levels with the default stack, so use an explicit stack when you do not control the shape.

**Morris traversal** needs O(1) extra space. It points the rightmost node of each left subtree back at its ancestor, follows that thread to return, then removes it. It writes to the tree while reading, so it is unsafe when other threads read the same tree.

## Binary search tree

Smaller keys go left and larger keys go right, **compared with every ancestor**, not only the parent.

Deleting a node with two children: copy its inorder successor (leftmost node of the right subtree) into it, then delete the successor, which has at most one child.

| | Random inserts | Sorted inserts |
|---|---|---|
| Height | O(log n) | n |
| Search, insert, delete | O(log n) | O(n) |

Sorted input is normal in production (ids, timestamps), which is why plain BSTs are not used there. See [balanced trees](02-balanced-trees.md).

## The pattern behind most tree questions

Return to the parent what it can extend. Record separately the best answer seen anywhere.

```java
static int height(TreeNode node, int[] best) {
    if (node == null) return 0;
    int left = height(node.left, best);
    int right = height(node.right, best);
    best[0] = Math.max(best[0], left + right); // a path that bends here: a candidate answer
    return 1 + Math.max(left, right);          // a path that goes straight up: what the parent needs
}
```

That is the diameter. Maximum path sum, balance checks and largest BST subtree have the same shape.

## Lowest common ancestor

| Situation | Method | Build | Query |
|---|---|---|---|
| One query on a binary tree | Recursive search | none | O(n) |
| BST | Walk down until the keys split | none | O(height) |
| Many queries, fixed tree | Binary lifting | O(n log n) | O(log n) |
| Very many queries, fixed tree | Euler tour and [sparse table](03-range-queries.md) | O(n log n) | O(1) |
| All queries known in advance | Tarjan, with Union-Find | | nearly O(n + q) in total |

**Binary lifting** stores the 2^k-th ancestor of every node. Any jump is a sum of powers of two, and `up[k][v] = up[k-1][up[k-1][v]]`.

## Serialization

Preorder with null markers is unambiguous on its own. Without markers you need inorder plus one other order, and distinct values. Limit the depth and size of any tree you parse from outside: deeply nested input is a cheap way to crash a recursive parser.

## Common mistakes

- Validating a BST by comparing each node with its parent only.
- Using `int` bounds in that check, which breaks on `Integer.MIN_VALUE`.
- Mixing height in nodes with height in edges.
- Calling `height()` inside another recursion, which turns O(n) into O(n²).

Labs: [01 Traversals](../labs/src/starter/java/com/trees/labs/Lab01Traversals.java), [02 Binary Search Tree](../labs/src/starter/java/com/trees/labs/Lab02BinarySearchTree.java), [03 Tree Algorithms](../labs/src/starter/java/com/trees/labs/Lab03TreeAlgorithms.java), [23 Binary Lifting](../labs/src/starter/java/com/trees/labs/Lab23BinaryLifting.java)
