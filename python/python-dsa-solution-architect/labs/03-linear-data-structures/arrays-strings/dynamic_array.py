"""A growable array over fixed-size blocks, as ``list`` works underneath."""

from collections.abc import Iterable, Iterator
from typing import Any, Generic, TypeVar

T = TypeVar("T")


class DynamicArray(Generic[T]):
    """Append/pop O(1) amortized, index O(1), insert/delete O(n).

    Doubles when full and halves at one-quarter full; the gap between the two thresholds stops
    alternating append/pop from resizing every time.
    """

    def __init__(self, items: Iterable[T] = ()) -> None:
        self._block: list[Any] = [None]
        self._size = 0
        for item in items:
            self.append(item)

    def __len__(self) -> int:
        return self._size

    @property
    def capacity(self) -> int:
        return len(self._block)

    def __iter__(self) -> Iterator[T]:
        return (self._block[i] for i in range(self._size))

    def _index(self, index: int) -> int:
        position = index + self._size if index < 0 else index
        if not 0 <= position < self._size:
            raise IndexError("index out of range")
        return position

    def __getitem__(self, index: int) -> T:
        item: T = self._block[self._index(index)]
        return item

    def __setitem__(self, index: int, value: T) -> None:
        self._block[self._index(index)] = value

    def _resize(self, capacity: int) -> None:
        block: list[Any] = [None] * capacity
        for i in range(self._size):
            block[i] = self._block[i]
        self._block = block

    def append(self, value: T) -> None:
        self.insert(self._size, value)

    def insert(self, index: int, value: T) -> None:
        """Insert before ``index`` (0..len), shifting the tail right."""
        if not 0 <= index <= self._size:
            raise IndexError("index out of range")
        if self._size == self.capacity:
            self._resize(2 * self.capacity)
        for i in range(self._size, index, -1):
            self._block[i] = self._block[i - 1]
        self._block[index] = value
        self._size += 1

    def pop(self, index: int = -1) -> T:
        position = self._index(index)
        value: T = self._block[position]
        for i in range(position, self._size - 1):
            self._block[i] = self._block[i + 1]
        self._size -= 1
        self._block[self._size] = None  # drop the reference so it can be collected
        if 0 < self._size <= self.capacity // 4:
            self._resize(self.capacity // 2)
        return value
