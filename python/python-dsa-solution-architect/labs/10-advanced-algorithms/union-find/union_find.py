"""Disjoint sets with union by size and path halving."""

from collections.abc import Hashable
from typing import Generic, TypeVar

N = TypeVar("N", bound=Hashable)


class UnionFind(Generic[N]):
    """Near-constant amortized operations (inverse Ackermann). Items are added on first use.

    Suits connectivity that only grows; it cannot split a set again.
    """

    def __init__(self) -> None:
        self._parent: dict[N, N] = {}
        self._size: dict[N, int] = {}

    def find(self, item: N) -> N:
        """Return the representative of the item's set."""
        if item not in self._parent:
            self._parent[item], self._size[item] = item, 1
        while self._parent[item] != item:
            self._parent[item] = self._parent[self._parent[item]]
            item = self._parent[item]
        return item

    def union(self, a: N, b: N) -> bool:
        """Join two sets; return False if they were already joined."""
        a, b = self.find(a), self.find(b)
        if a == b:
            return False
        if self._size[a] < self._size[b]:
            a, b = b, a
        self._parent[b] = a
        self._size[a] += self._size.pop(b)
        return True

    def connected(self, a: N, b: N) -> bool:
        return self.find(a) == self.find(b)

    def set_count(self) -> int:
        return len(self._size)
