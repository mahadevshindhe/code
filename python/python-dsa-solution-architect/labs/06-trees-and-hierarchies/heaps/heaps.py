"""Binary heap, and an addressable heap whose priorities can change."""

from collections.abc import Hashable, Iterable
from typing import Generic, TypeVar

from typing_protocols import LT

K = TypeVar("K", bound=Hashable)


class MinHeap(Generic[LT]):
    """Push/pop O(log n), peek O(1), build O(n). ``heapq`` is the C equivalent."""

    def __init__(self, items: Iterable[LT] = ()) -> None:
        self._items = list(items)
        for i in reversed(range(len(self._items) // 2)):
            self._sift_down(i)

    def __len__(self) -> int:
        return len(self._items)

    def peek(self) -> LT:
        return self._items[0]

    def push(self, item: LT) -> None:
        self._items.append(item)
        self._sift_up(len(self._items) - 1)

    def pop(self) -> LT:
        self._swap(0, len(self._items) - 1)
        item = self._items.pop()
        self._sift_down(0)
        return item

    def _swap(self, i: int, j: int) -> None:
        self._items[i], self._items[j] = self._items[j], self._items[i]

    def _sift_up(self, i: int) -> None:
        while i and self._items[i] < self._items[(i - 1) // 2]:
            self._swap(i, (i - 1) // 2)
            i = (i - 1) // 2

    def _sift_down(self, i: int) -> None:
        while (child := 2 * i + 1) < len(self._items):
            if child + 1 < len(self._items) and self._items[child + 1] < self._items[child]:
                child += 1
            if not self._items[child] < self._items[i]:
                return
            self._swap(i, child)
            i = child


class _Entry(Generic[K, LT]):
    __slots__ = ("key", "priority")

    def __init__(self, key: K, priority: LT) -> None:
        self.key, self.priority = key, priority

    def __lt__(self, other: "_Entry[K, LT]") -> bool:
        return self.priority < other.priority


class IndexedHeap(MinHeap[_Entry[K, LT]]):
    """Min-heap of unique keys with O(log n) priority updates, for Dijkstra, Prim, timers."""

    def __init__(self) -> None:
        super().__init__()
        self._index: dict[K, int] = {}

    def __contains__(self, key: object) -> bool:
        return key in self._index

    def _swap(self, i: int, j: int) -> None:
        super()._swap(i, j)
        self._index[self._items[i].key] = i
        self._index[self._items[j].key] = j

    def set(self, key: K, priority: LT) -> None:
        """Insert the key, or change its priority in either direction."""
        i = self._index.get(key)
        if i is None:
            self._index[key] = len(self._items)
            self.push(_Entry(key, priority))
            return
        self._items[i].priority = priority
        self._sift_up(i)
        self._sift_down(self._index[key])

    def pop_min(self) -> tuple[K, LT]:
        entry = self.pop()
        del self._index[entry.key]
        return entry.key, entry.priority
