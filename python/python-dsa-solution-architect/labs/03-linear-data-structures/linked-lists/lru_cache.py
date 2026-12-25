"""LRU cache: a hash map for lookup plus a doubly linked list for recency."""

from collections.abc import Hashable
from typing import Any, Generic, TypeVar

K = TypeVar("K", bound=Hashable)
V = TypeVar("V")


class _Link:
    __slots__ = ("key", "value", "previous", "next")

    def __init__(self, key: Any = None, value: Any = None) -> None:
        self.key, self.value = key, value
        self.previous: _Link = self
        self.next: _Link = self


class LRUCache(Generic[K, V]):
    """All operations O(1). Not thread-safe.

    LRU suits temporal locality; a full scan evicts the whole working set, where LFU, ARC or
    TinyLFU admission hold up better.
    """

    def __init__(self, capacity: int) -> None:
        if capacity < 1:
            raise ValueError("capacity must be at least 1")
        self.capacity = capacity
        self._links: dict[K, _Link] = {}
        self._root = _Link()  # sentinel: root.next is most recent, root.previous least recent

    def __len__(self) -> int:
        return len(self._links)

    def __contains__(self, key: object) -> bool:
        """Membership test that does not affect recency."""
        return key in self._links

    @staticmethod
    def _unlink(link: _Link) -> None:
        link.previous.next, link.next.previous = link.next, link.previous

    def _push_front(self, link: _Link) -> None:
        link.previous, link.next = self._root, self._root.next
        self._root.next.previous = link
        self._root.next = link

    def get(self, key: K) -> V | None:
        link = self._links.get(key)
        if link is None:
            return None
        self._unlink(link)
        self._push_front(link)
        value: V = link.value
        return value

    def put(self, key: K, value: V) -> K | None:
        """Store a value and return the evicted key, if any."""
        if key in self._links:
            link = self._links[key]
            link.value = value
            self._unlink(link)
            self._push_front(link)
            return None
        evicted: K | None = None
        if len(self._links) == self.capacity:
            evicted = self._root.previous.key
            self.remove(self._root.previous.key)
        link = self._links[key] = _Link(key, value)
        self._push_front(link)
        return evicted

    def remove(self, key: K) -> bool:
        link = self._links.pop(key, None)
        if link is None:
            return False
        self._unlink(link)
        return True
