"""Binary search over data and over answer spaces."""

from collections.abc import Callable, Sequence

from typing_protocols import LT


def first_true(low: int, high: int, predicate: Callable[[int], bool]) -> int:
    """Return the smallest x in [low, high) with ``predicate(x)``, or ``high`` if none.

    The predicate must be monotonic (False... then True...). This one loop covers bounds,
    capacity planning ("smallest fleet that meets the SLO") and ``git bisect``. O(log n) calls.
    """
    while low < high:
        middle = (low + high) // 2
        if predicate(middle):
            high = middle
        else:
            low = middle + 1
    return low


def lower_bound(ordered: Sequence[LT], target: LT) -> int:
    """First index whose value is >= target."""
    return first_true(0, len(ordered), lambda i: not ordered[i] < target)


def upper_bound(ordered: Sequence[LT], target: LT) -> int:
    """First index whose value is > target."""
    return first_true(0, len(ordered), lambda i: target < ordered[i])


def binary_search(ordered: Sequence[LT], target: LT) -> int | None:
    """Index of the first match, or None."""
    i = lower_bound(ordered, target)
    return i if i < len(ordered) and not target < ordered[i] else None


def search_rotated(values: Sequence[int], target: int) -> int | None:
    """Search a sorted sequence of distinct values that was rotated. O(log n)."""
    if not values:
        return None
    pivot = first_true(0, len(values), lambda i: values[i] <= values[-1])
    low, high = (pivot, len(values)) if target <= values[-1] else (0, pivot)
    i = first_true(low, high, lambda i: values[i] >= target)
    return i if i < high and values[i] == target else None
