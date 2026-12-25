"""Comparison sorts. Omega(n log n) in the worst case; use built-in Timsort in real code."""

import random
from collections.abc import Iterable

from typing_protocols import LT


def insertion_sort(items: Iterable[LT]) -> list[LT]:
    """Stable. O(n^2), but O(n) on nearly sorted input, hence its use for small runs."""
    result = list(items)
    for i, value in enumerate(result):
        j = i
        while j > 0 and value < result[j - 1]:
            result[j] = result[j - 1]
            j -= 1
        result[j] = value
    return result


def merge(left: list[LT], right: list[LT]) -> list[LT]:
    """Merge sorted lists, taking from ``left`` on ties to stay stable."""
    merged: list[LT] = []
    i = j = 0
    while i < len(left) and j < len(right):
        if right[j] < left[i]:
            merged.append(right[j])
            j += 1
        else:
            merged.append(left[i])
            i += 1
    return merged + left[i:] + right[j:]


def merge_sort(items: Iterable[LT]) -> list[LT]:
    """Stable. O(n log n) always, O(n) space."""
    result = list(items)
    if len(result) < 2:
        return result
    middle = len(result) // 2
    return merge(merge_sort(result[:middle]), merge_sort(result[middle:]))


def partition(values: list[LT], low: int, high: int) -> tuple[int, int]:
    """Three-way partition of values[low..high] around a random pivot.

    Returns the bounds of the pivot-equal block, so duplicates are never revisited.
    """
    pivot = values[random.randint(low, high)]
    i = low
    while i <= high:
        if values[i] < pivot:
            values[low], values[i] = values[i], values[low]
            low, i = low + 1, i + 1
        elif pivot < values[i]:
            values[i], values[high] = values[high], values[i]
            high -= 1
        else:
            i += 1
    return low, high


def quick_sort(items: Iterable[LT]) -> list[LT]:
    """Not stable. O(n log n) expected; the random pivot defeats adversarial input."""
    result = list(items)
    pending = [(0, len(result) - 1)]
    while pending:
        low, high = pending.pop()
        if low < high:
            left, right = partition(result, low, high)
            pending += [(low, left - 1), (right + 1, high)]
    return result


def heap_sort(items: Iterable[LT]) -> list[LT]:
    """Not stable. O(n log n) always with O(1) extra space, but poor cache locality."""
    heap = list(items)

    def sift_down(i: int, size: int) -> None:
        while (child := 2 * i + 1) < size:
            if child + 1 < size and heap[child] < heap[child + 1]:
                child += 1
            if not heap[i] < heap[child]:
                return
            heap[i], heap[child] = heap[child], heap[i]
            i = child

    for i in reversed(range(len(heap) // 2)):
        sift_down(i, len(heap))
    for end in reversed(range(1, len(heap))):
        heap[0], heap[end] = heap[end], heap[0]
        sift_down(0, end)
    return heap
