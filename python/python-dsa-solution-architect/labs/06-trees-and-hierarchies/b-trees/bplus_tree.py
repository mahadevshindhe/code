"""B+ tree: values live only in linked leaves, which makes range scans sequential."""

from bisect import bisect_left, bisect_right
from collections.abc import Iterator
from typing import Any, Generic, TypeVar

from typing_protocols import LT

V = TypeVar("V")


class _Page:
    __slots__ = ("keys", "children", "values", "next")

    def __init__(self, keys: list[Any]) -> None:
        self.keys = keys
        self.children: list[_Page] = []  # inner pages only
        self.values: list[Any] = []  # leaves only
        self.next: _Page | None = None  # leaves only


class BPlusTree(Generic[LT, V]):
    """Ordered map; get and set O(log n), range scan O(log n + results).

    shortcut: no deletion. Add leaf merging if you need it; many engines only mark rows dead
    and reclaim pages later (PostgreSQL vacuum, for example).
    """

    def __init__(self, max_keys: int = 4) -> None:
        if max_keys < 3:
            raise ValueError("max_keys must be at least 3")
        self._max_keys = max_keys
        self._root = _Page([])

    def _descend(self, key: LT) -> list[tuple[_Page, int]]:
        """Return the path to the leaf as ``(page, child index taken)``; the leaf comes last."""
        path, page = [], self._root
        while page.children:
            i = bisect_right(page.keys, key)
            path.append((page, i))
            page = page.children[i]
        return [*path, (page, bisect_left(page.keys, key))]

    def get(self, key: LT) -> V | None:
        leaf, i = self._descend(key)[-1]
        if i < len(leaf.keys) and not key < leaf.keys[i]:
            value: V = leaf.values[i]
            return value
        return None

    def set(self, key: LT, value: V) -> None:
        path = self._descend(key)
        page, i = path.pop()
        if i < len(page.keys) and not key < page.keys[i]:
            page.values[i] = value
            return
        page.keys.insert(i, key)
        page.values.insert(i, value)
        while len(page.keys) > self._max_keys:
            separator, sibling = self._split(page)
            if not path:
                self._root = _Page([separator])
                self._root.children = [page, sibling]
                return
            page, i = path.pop()
            page.keys.insert(i, separator)
            page.children.insert(i + 1, sibling)

    @staticmethod
    def _split(page: _Page) -> tuple[Any, _Page]:
        middle = len(page.keys) // 2
        separator = page.keys[middle]
        if page.children:  # inner: the separator moves up
            sibling = _Page(page.keys[middle + 1 :])
            sibling.children = page.children[middle + 1 :]
            del page.children[middle + 1 :]
        else:  # leaf: the separator is copied up and the leaf keeps its data
            sibling = _Page(page.keys[middle:])
            sibling.values = page.values[middle:]
            del page.values[middle:]
            sibling.next, page.next = page.next, sibling
        del page.keys[middle:]
        return separator, sibling

    def range(self, low: LT, high: LT) -> Iterator[tuple[LT, V]]:
        """Yield entries with ``low <= key < high`` in key order."""
        leaf, i = self._descend(low)[-1]
        page: _Page | None = leaf
        while page is not None:
            for key, value in zip(page.keys[i:], page.values[i:], strict=True):
                if not key < high:
                    return
                yield key, value
            page, i = page.next, 0
