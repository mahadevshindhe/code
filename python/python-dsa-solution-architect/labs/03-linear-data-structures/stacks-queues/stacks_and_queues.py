"""Stack and queue variants with stronger guarantees than a bare list."""

from collections import deque
from collections.abc import Iterator, Sequence
from typing import Any, Generic, TypeVar

from typing_protocols import LT

T = TypeVar("T")


class MinStack(Generic[LT]):
    """Stack with O(1) minimum, by storing the running minimum beside each item."""

    def __init__(self) -> None:
        self._items: list[tuple[LT, LT]] = []

    def __len__(self) -> int:
        return len(self._items)

    def push(self, value: LT) -> None:
        low = min(value, self._items[-1][1]) if self._items else value
        self._items.append((value, low))

    def pop(self) -> LT:
        return self._items.pop()[0]

    def minimum(self) -> LT:
        return self._items[-1][1]


class RingBuffer(Generic[T]):
    """Fixed-capacity FIFO with O(1) operations and no allocation after construction.

    ``put`` refuses when full, giving producers backpressure. Use ``deque(maxlen=n)`` when
    silently dropping the oldest item is acceptable instead.
    """

    def __init__(self, capacity: int) -> None:
        if capacity < 1:
            raise ValueError("capacity must be at least 1")
        self._slots: list[Any] = [None] * capacity
        self._head = 0
        self._size = 0

    def __len__(self) -> int:
        return self._size

    def put(self, item: T) -> bool:
        """Enqueue and return True, or return False when full."""
        if self._size == len(self._slots):
            return False
        self._slots[(self._head + self._size) % len(self._slots)] = item
        self._size += 1
        return True

    def get(self) -> T:
        if not self._size:
            raise IndexError("get from empty buffer")
        item: T = self._slots[self._head]
        self._slots[self._head] = None
        self._head = (self._head + 1) % len(self._slots)
        self._size -= 1
        return item


class TwoStackQueue(Generic[T]):
    """FIFO from two stacks: each item moves once, so O(1) amortized."""

    def __init__(self) -> None:
        self._inbox: list[T] = []
        self._outbox: list[T] = []

    def __len__(self) -> int:
        return len(self._inbox) + len(self._outbox)

    def enqueue(self, item: T) -> None:
        self._inbox.append(item)

    def dequeue(self) -> T:
        if not self._outbox:
            while self._inbox:
                self._outbox.append(self._inbox.pop())
        return self._outbox.pop()


def sliding_window_max(values: Sequence[LT], window: int) -> Iterator[LT]:
    """Yield each window's maximum with a monotonic deque. O(n) total, O(window) space."""
    if window < 1:
        raise ValueError("window must be at least 1")
    candidates: deque[int] = deque()  # indexes whose values are decreasing
    for i, value in enumerate(values):
        while candidates and not value < values[candidates[-1]]:
            candidates.pop()
        candidates.append(i)
        if candidates[0] <= i - window:
            candidates.popleft()
        if i >= window - 1:
            yield values[candidates[0]]
