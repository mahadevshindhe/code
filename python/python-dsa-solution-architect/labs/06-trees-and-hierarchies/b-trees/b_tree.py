"""B-tree: wide, shallow nodes that match disk pages."""

from bisect import bisect_left, insort
from collections.abc import Iterable, Iterator
from typing import Generic

from typing_protocols import LT


class _BNode(Generic[LT]):
    __slots__ = ("keys", "children")

    def __init__(self, keys: list[LT], children: "list[_BNode[LT]]") -> None:
        self.keys = keys
        self.children = children  # empty for a leaf


class BTree(Generic[LT]):
    """Ordered set of minimum degree ``t``: nodes hold t-1 to 2t-1 keys (the root may hold fewer).

    Search, insert and delete touch O(log_t n) nodes. With t in the hundreds, a billion keys
    are four or five page reads away.
    """

    def __init__(self, values: Iterable[LT] = (), t: int = 3) -> None:
        if t < 2:
            raise ValueError("minimum degree must be at least 2")
        self._t = t
        self._root: _BNode[LT] = _BNode([], [])
        for value in values:
            self.add(value)

    def __iter__(self) -> Iterator[LT]:
        def walk(node: _BNode[LT]) -> Iterator[LT]:
            if not node.children:
                yield from node.keys
                return
            for child, key in zip(node.children, node.keys, strict=False):
                yield from walk(child)
                yield key
            yield from walk(node.children[-1])

        return walk(self._root)

    @staticmethod
    def _position(node: _BNode[LT], key: LT) -> tuple[int, bool]:
        i = bisect_left(node.keys, key)
        return i, i < len(node.keys) and not key < node.keys[i]

    def __contains__(self, key: LT) -> bool:
        node = self._root
        while True:
            i, found = self._position(node, key)
            if found or not node.children:
                return found
            node = node.children[i]

    def _split_child(self, parent: _BNode[LT], i: int) -> None:
        t, child = self._t, parent.children[i]
        sibling = _BNode(child.keys[t:], child.children[t:])
        parent.keys.insert(i, child.keys[t - 1])
        parent.children.insert(i + 1, sibling)
        del child.keys[t - 1 :], child.children[t:]

    def add(self, key: LT) -> None:
        """Insert in one downward pass, splitting full nodes on the way; ignores duplicates."""
        if key in self:
            return
        full = 2 * self._t - 1
        if len(self._root.keys) == full:
            self._root = _BNode([], [self._root])
            self._split_child(self._root, 0)
        node = self._root
        while node.children:
            i = bisect_left(node.keys, key)
            if len(node.children[i].keys) == full:
                self._split_child(node, i)
                i += node.keys[i] < key
            node = node.children[i]
        insort(node.keys, key)

    def remove(self, key: LT) -> None:
        """Delete; raises KeyError when absent."""
        if key not in self:
            raise KeyError(key)
        self._delete(self._root, key)
        if not self._root.keys and self._root.children:
            self._root = self._root.children[0]

    def _delete(self, node: _BNode[LT], key: LT) -> None:
        i, found = self._position(node, key)
        if not node.children:
            del node.keys[i]
            return
        if found:
            left, right = node.children[i], node.children[i + 1]
            if len(left.keys) >= self._t:
                while left.children:
                    left = left.children[-1]
                node.keys[i] = left.keys[-1]
                self._delete(node.children[i], node.keys[i])
            elif len(right.keys) >= self._t:
                while right.children:
                    right = right.children[0]
                node.keys[i] = right.keys[0]
                self._delete(node.children[i + 1], node.keys[i])
            else:
                self._merge(node, i)
                self._delete(left, key)
            return
        self._delete(self._with_spare_key(node, i), key)

    def _merge(self, node: _BNode[LT], i: int) -> None:
        """Fold separator ``i`` and the child to its right into the child to its left."""
        left, right = node.children[i], node.children.pop(i + 1)
        left.keys += [node.keys.pop(i), *right.keys]
        left.children += right.children

    def _with_spare_key(self, node: _BNode[LT], i: int) -> _BNode[LT]:
        """Return child ``i`` holding at least t keys, borrowing or merging when needed."""
        child = node.children[i]
        if len(child.keys) >= self._t:
            return child
        if i > 0 and len(node.children[i - 1].keys) >= self._t:
            left = node.children[i - 1]
            child.keys.insert(0, node.keys[i - 1])
            node.keys[i - 1] = left.keys.pop()
            if left.children:
                child.children.insert(0, left.children.pop())
            return child
        if i < len(node.keys) and len(node.children[i + 1].keys) >= self._t:
            right = node.children[i + 1]
            child.keys.append(node.keys[i])
            node.keys[i] = right.keys.pop(0)
            if right.children:
                child.children.append(right.children.pop(0))
            return child
        i = min(i, len(node.keys) - 1)
        self._merge(node, i)
        return node.children[i]
