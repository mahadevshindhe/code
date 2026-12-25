"""Binary search tree with iterative traversals."""

from collections import deque
from collections.abc import Iterable, Iterator
from dataclasses import dataclass
from typing import Generic

from typing_protocols import LT


@dataclass(slots=True, eq=False)
class TreeNode(Generic[LT]):
    value: LT
    left: "TreeNode[LT] | None" = None
    right: "TreeNode[LT] | None" = None


def in_order(root: TreeNode[LT] | None) -> Iterator[LT]:
    """Left, node, right: sorted order for a BST. O(n) time, O(height) space."""
    stack: list[TreeNode[LT]] = []
    while stack or root is not None:
        while root is not None:
            stack.append(root)
            root = root.left
        node = stack.pop()
        yield node.value
        root = node.right


def pre_order(root: TreeNode[LT] | None) -> Iterator[LT]:
    """Node, left, right: suits copying or serializing a tree."""
    stack = [root]
    while stack:
        node = stack.pop()
        if node is not None:
            yield node.value
            stack += [node.right, node.left]


def level_order(root: TreeNode[LT] | None) -> list[list[LT]]:
    """Breadth-first, one list per level."""
    levels: list[list[LT]] = []
    queue = deque([root] if root is not None else [])
    while queue:
        level = [queue.popleft() for _ in range(len(queue))]
        levels.append([node.value for node in level])
        queue.extend(child for node in level for child in (node.left, node.right) if child)
    return levels


class BinarySearchTree(Generic[LT]):
    """Set of ordered values. O(height): log n on random input, n on sorted input.

    That worst case is why real indexes use balanced trees or B-trees.
    """

    def __init__(self, values: Iterable[LT] = ()) -> None:
        self.root: TreeNode[LT] | None = None
        for value in values:
            self.add(value)

    def __iter__(self) -> Iterator[LT]:
        return in_order(self.root)

    def _locate(self, value: LT) -> tuple[TreeNode[LT] | None, TreeNode[LT] | None]:
        """Return ``(node, parent)`` for a value; node is None when absent."""
        parent, node = None, self.root
        while node is not None and (value < node.value or node.value < value):
            parent, node = node, node.left if value < node.value else node.right
        return node, parent

    def __contains__(self, value: LT) -> bool:
        return self._locate(value)[0] is not None

    def add(self, value: LT) -> bool:
        """Insert and return True, or return False for a duplicate."""
        node, parent = self._locate(value)
        if node is not None:
            return False
        if parent is None:
            self.root = TreeNode(value)
        elif value < parent.value:
            parent.left = TreeNode(value)
        else:
            parent.right = TreeNode(value)
        return True

    def remove(self, value: LT) -> bool:
        node, parent = self._locate(value)
        if node is None:
            return False
        if node.left is not None and node.right is not None:
            # two children: take the in-order successor's value, then unlink the successor
            target, parent, node = node, node, node.right
            while node.left is not None:
                parent, node = node, node.left
            target.value = node.value
        child = node.left if node.left is not None else node.right
        if parent is None:
            self.root = child
        elif parent.left is node:
            parent.left = child
        else:
            parent.right = child
        return True
