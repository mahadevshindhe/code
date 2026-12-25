"""Solutions to the level 6 exercises (problem statements are in the level README)."""

import heapq
import math

from binary_search_tree import TreeNode


def is_valid_bst(root: TreeNode[int] | None) -> bool:
    """Check strict ordering by carrying bounds down, not just comparing children. O(n)."""
    stack: list[tuple[TreeNode[int] | None, float, float]] = [(root, -math.inf, math.inf)]
    while stack:
        node, low, high = stack.pop()
        if node is None:
            continue
        if not low < node.value < high:
            return False
        stack += [(node.left, low, node.value), (node.right, node.value, high)]
    return True


def lowest_common_ancestor(root: TreeNode[int] | None, a: int, b: int) -> int | None:
    """Split point of the two search paths in a BST. O(height). Assumes both values exist."""
    while root is not None:
        if max(a, b) < root.value:
            root = root.left
        elif min(a, b) > root.value:
            root = root.right
        else:
            return root.value
    return None


class RunningMedian:
    """Median of a stream from two heaps: O(log n) per value, O(1) per query."""

    def __init__(self) -> None:
        self._lower: list[float] = []  # max-heap, stored negated
        self._upper: list[float] = []

    def add(self, value: float) -> None:
        heapq.heappush(self._lower, -heapq.heappushpop(self._upper, value))
        if len(self._lower) > len(self._upper) + 1:
            heapq.heappush(self._upper, -heapq.heappop(self._lower))

    def median(self) -> float:
        if not self._lower:
            raise ValueError("no values yet")
        if len(self._lower) > len(self._upper):
            return -self._lower[0]
        return (self._upper[0] - self._lower[0]) / 2
