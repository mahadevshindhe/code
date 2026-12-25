"""Prefix sums: pay O(n) once, then answer any range in O(1)."""

from collections import Counter
from collections.abc import Iterable, Sequence
from itertools import accumulate


class RangeSum:
    """Immutable range-sum index. If the data changes, use a Fenwick tree instead."""

    def __init__(self, values: Iterable[int]) -> None:
        self._prefix = list(accumulate(values, initial=0))

    def total(self, start: int, stop: int) -> int:
        """Sum of values[start:stop]."""
        if not 0 <= start <= stop < len(self._prefix):
            raise IndexError("invalid range")
        return self._prefix[stop] - self._prefix[start]


def count_subarrays_with_sum(values: Iterable[int], target: int) -> int:
    """Number of contiguous ranges adding to ``target``; negatives allowed. O(n)."""
    seen = Counter([0])
    running = count = 0
    for value in values:
        running += value
        count += seen[running - target]
        seen[running] += 1
    return count


def apply_range_updates(length: int, updates: Sequence[tuple[int, int, int]]) -> list[int]:
    """Difference array: apply ``(start, stop, delta)`` updates in O(length + updates).

    Computes concurrent sessions per minute from intervals, for example.
    """
    difference = [0] * (length + 1)
    for start, stop, delta in updates:
        if not 0 <= start <= stop <= length:
            raise IndexError("invalid range")
        difference[start] += delta
        difference[stop] -= delta
    return list(accumulate(difference[:-1]))
