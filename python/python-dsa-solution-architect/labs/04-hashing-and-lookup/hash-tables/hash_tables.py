"""Hash maps with the two classic collision strategies."""

from abc import abstractmethod
from collections.abc import Hashable, Iterator, MutableMapping
from typing import Any, TypeVar

K = TypeVar("K", bound=Hashable)
V = TypeVar("V")

_EMPTY: Any = object()
_DELETED: Any = object()


class _HashMap(MutableMapping[K, V]):
    """Shared sizing: capacity is a power of two and doubles past ``max_load``."""

    max_load: float

    def __init__(self) -> None:
        self._size = 0
        self._allocate(8)

    def __len__(self) -> int:
        return self._size

    @abstractmethod
    def _allocate(self, capacity: int) -> None: ...

    def _rebuild(self, capacity: int) -> None:
        items = list(self.items())
        self._size = 0
        self._allocate(capacity)
        for key, value in items:
            self[key] = value


class ChainedHashMap(_HashMap[K, V]):
    """Separate chaining: O(1) expected, O(n) worst case; degrades gently as load rises."""

    max_load = 1.0

    def _allocate(self, capacity: int) -> None:
        self._buckets: list[list[tuple[K, V]]] = [[] for _ in range(capacity)]

    def _bucket(self, key: K) -> list[tuple[K, V]]:
        return self._buckets[hash(key) & (len(self._buckets) - 1)]

    def __iter__(self) -> Iterator[K]:
        return (key for bucket in self._buckets for key, _ in bucket)

    def __getitem__(self, key: K) -> V:
        for existing, value in self._bucket(key):
            if existing == key:
                return value
        raise KeyError(key)

    def __setitem__(self, key: K, value: V) -> None:
        bucket = self._bucket(key)
        for i, (existing, _) in enumerate(bucket):
            if existing == key:
                bucket[i] = (key, value)
                return
        bucket.append((key, value))
        self._size += 1
        if self._size > self.max_load * len(self._buckets):
            self._rebuild(2 * len(self._buckets))

    def __delitem__(self, key: K) -> None:
        bucket = self._bucket(key)
        for i, (existing, _) in enumerate(bucket):
            if existing == key:
                del bucket[i]
                self._size -= 1
                return
        raise KeyError(key)


class OpenAddressingHashMap(_HashMap[K, V]):
    """Linear probing: cache-friendly, but clusters form quickly at high load.

    Deletion leaves a tombstone so probe sequences stay intact; tombstones count towards the
    load and are cleared on rebuild.
    """

    max_load = 0.6

    def _allocate(self, capacity: int) -> None:
        self._keys: list[Any] = [_EMPTY] * capacity
        self._values: list[Any] = [None] * capacity
        self._used = 0  # live entries plus tombstones

    def __iter__(self) -> Iterator[K]:
        return (key for key in self._keys if key is not _EMPTY and key is not _DELETED)

    def _find(self, key: K) -> tuple[int, bool]:
        """Return ``(slot, found)``; when absent, the slot is where the key should go."""
        mask = len(self._keys) - 1
        slot = hash(key) & mask
        reusable = -1
        while self._keys[slot] is not _EMPTY:
            if self._keys[slot] is _DELETED:
                reusable = slot if reusable < 0 else reusable
            elif self._keys[slot] == key:
                return slot, True
            slot = (slot + 1) & mask
        return (slot if reusable < 0 else reusable), False

    def __getitem__(self, key: K) -> V:
        slot, found = self._find(key)
        if not found:
            raise KeyError(key)
        value: V = self._values[slot]
        return value

    def __setitem__(self, key: K, value: V) -> None:
        slot, found = self._find(key)
        if not found:
            self._used += self._keys[slot] is _EMPTY
            self._keys[slot] = key
            self._size += 1
        self._values[slot] = value
        if self._used > self.max_load * len(self._keys):
            # mostly tombstones: rebuild at the same size instead of growing
            grow = 2 if self._size > self.max_load * len(self._keys) / 2 else 1
            self._rebuild(grow * len(self._keys))

    def __delitem__(self, key: K) -> None:
        slot, found = self._find(key)
        if not found:
            raise KeyError(key)
        self._keys[slot], self._values[slot] = _DELETED, None
        self._size -= 1
