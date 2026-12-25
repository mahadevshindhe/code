"""AVL tree: a BST that rebalances so height stays below 1.44 log2(n)."""

from collections.abc import Iterable, Iterator
from typing import Generic

from typing_protocols import LT


class _AVLNode(Generic[LT]):
    __slots__ = ("value", "left", "right", "height")

    def __init__(self, value: LT) -> None:
        self.value = value
        self.left: _AVLNode[LT] | None = None
        self.right: _AVLNode[LT] | None = None
        self.height = 1


def _height(node: _AVLNode[LT] | None) -> int:
    return node.height if node else 0


def _update(node: _AVLNode[LT]) -> None:
    node.height = 1 + max(_height(node.left), _height(node.right))


def _rotate_right(node: _AVLNode[LT]) -> _AVLNode[LT]:
    pivot = node.left
    assert pivot is not None
    node.left, pivot.right = pivot.right, node
    _update(node)
    _update(pivot)
    return pivot


def _rotate_left(node: _AVLNode[LT]) -> _AVLNode[LT]:
    pivot = node.right
    assert pivot is not None
    node.right, pivot.left = pivot.left, node
    _update(node)
    _update(pivot)
    return pivot


def _rebalance(node: _AVLNode[LT]) -> _AVLNode[LT]:
    _update(node)
    balance = _height(node.left) - _height(node.right)
    if balance > 1:
        assert node.left is not None
        if _height(node.left.left) < _height(node.left.right):
            node.left = _rotate_left(node.left)
        return _rotate_right(node)
    if balance < -1:
        assert node.right is not None
        if _height(node.right.right) < _height(node.right.left):
            node.right = _rotate_right(node.right)
        return _rotate_left(node)
    return node


def _pop_min(node: _AVLNode[LT]) -> tuple[LT, _AVLNode[LT] | None]:
    if node.left is None:
        return node.value, node.right
    smallest, node.left = _pop_min(node.left)
    return smallest, _rebalance(node)


class AVLTree(Generic[LT]):
    """Ordered set with O(log n) search, insert and delete in the worst case.

    Recursion is safe here because balancing bounds the depth. Red-black trees rotate less on
    writes; AVL trees are shallower and so read slightly faster.
    """

    def __init__(self, values: Iterable[LT] = ()) -> None:
        self._root: _AVLNode[LT] | None = None
        for value in values:
            self.add(value)

    @property
    def height(self) -> int:
        return _height(self._root)

    def __iter__(self) -> Iterator[LT]:
        def walk(node: _AVLNode[LT] | None) -> Iterator[LT]:
            if node:
                yield from walk(node.left)
                yield node.value
                yield from walk(node.right)

        return walk(self._root)

    def __contains__(self, value: LT) -> bool:
        node = self._root
        while node:
            if value < node.value:
                node = node.left
            elif node.value < value:
                node = node.right
            else:
                return True
        return False

    def add(self, value: LT) -> None:
        """Insert; duplicates are ignored."""

        def insert(node: _AVLNode[LT] | None) -> _AVLNode[LT]:
            if node is None:
                return _AVLNode(value)
            if value < node.value:
                node.left = insert(node.left)
            elif node.value < value:
                node.right = insert(node.right)
            return _rebalance(node)

        self._root = insert(self._root)

    def remove(self, value: LT) -> None:
        """Delete; raises KeyError when absent."""

        def delete(node: _AVLNode[LT] | None) -> _AVLNode[LT] | None:
            if node is None:
                raise KeyError(value)
            if value < node.value:
                node.left = delete(node.left)
            elif node.value < value:
                node.right = delete(node.right)
            elif node.left is None or node.right is None:
                return node.left or node.right
            else:
                node.value, node.right = _pop_min(node.right)
            return _rebalance(node)

        self._root = delete(self._root)
