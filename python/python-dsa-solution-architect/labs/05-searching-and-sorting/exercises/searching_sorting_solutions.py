"""Solutions to the level 5 exercises (problem statements are in the level README)."""

from collections.abc import Iterable, Sequence

from binary_search import first_true
from comparison_sorts import partition
from typing_protocols import LT


def kth_smallest(items: Iterable[LT], k: int) -> LT:
    """Quickselect, ``k`` counted from 1. O(n) expected instead of O(n log n) for a full sort."""
    values = list(items)
    if not 1 <= k <= len(values):
        raise ValueError("k out of range")
    low, high = 0, len(values) - 1
    while True:
        left, right = partition(values, low, high)
        if k - 1 < left:
            high = left - 1
        elif k - 1 > right:
            low = right + 1
        else:
            return values[k - 1]


def merge_intervals(intervals: Iterable[tuple[int, int]]) -> list[tuple[int, int]]:
    """Merge overlapping or touching intervals, e.g. maintenance windows. O(n log n)."""
    merged: list[tuple[int, int]] = []
    for start, end in sorted(intervals):
        if merged and start <= merged[-1][1]:
            merged[-1] = (merged[-1][0], max(merged[-1][1], end))
        else:
            merged.append((start, end))
    return merged


def minimum_capacity(batches: Sequence[int], days: int) -> int:
    """Smallest daily capacity that processes batches in order within ``days``.

    Binary search on the answer. O(n log(sum)).
    """
    if not batches or days < 1:
        raise ValueError("need at least one batch and one day")

    def fits(capacity: int) -> bool:
        used, load = 1, 0
        for batch in batches:
            if load + batch > capacity:
                used, load = used + 1, 0
            load += batch
        return used <= days

    return first_true(max(batches), sum(batches), fits)
