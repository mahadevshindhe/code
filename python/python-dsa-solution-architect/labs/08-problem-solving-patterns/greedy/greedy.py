"""Greedy algorithms: correct only when local choices provably lead to a global optimum."""

import heapq
from collections import Counter
from collections.abc import Iterable, Sequence


def select_intervals(intervals: Iterable[tuple[int, int]]) -> list[tuple[int, int]]:
    """Most non-overlapping half-open intervals. O(n log n).

    Earliest finish first: by an exchange argument it never blocks more than any other choice.
    """
    chosen: list[tuple[int, int]] = []
    for start, end in sorted(intervals, key=lambda interval: interval[1]):
        if not chosen or start >= chosen[-1][1]:
            chosen.append((start, end))
    return chosen


def resources_needed(intervals: Iterable[tuple[int, int]]) -> int:
    """Fewest rooms or workers so no two overlapping half-open intervals share. O(n log n)."""
    busy_until: list[int] = []
    for start, end in sorted(intervals):
        if busy_until and busy_until[0] <= start:
            heapq.heapreplace(busy_until, end)
        else:
            heapq.heappush(busy_until, end)
    return len(busy_until)


def can_reach_end(jumps: Sequence[int]) -> bool:
    """Whether index 0 can reach the last index when jumps[i] is the longest hop. O(n)."""
    reach = 0
    for i, jump in enumerate(jumps):
        if i > reach:
            return False
        reach = max(reach, i + jump)
    return True


def huffman_codes(text: str) -> dict[str, str]:
    """Optimal prefix-free bit codes by character frequency. O(n + k log k)."""
    # the counter breaks ties, so symbol lists are never compared
    heap = [(count, i, [char]) for i, (char, count) in enumerate(Counter(text).items())]
    codes = {symbols[0]: "" for _, _, symbols in heap}
    if len(heap) == 1:
        return dict.fromkeys(codes, "0")
    heapq.heapify(heap)
    next_id = len(heap)
    while len(heap) > 1:
        low_count, _, low = heapq.heappop(heap)
        high_count, _, high = heapq.heappop(heap)
        for symbol in low:
            codes[symbol] = "0" + codes[symbol]
        for symbol in high:
            codes[symbol] = "1" + codes[symbol]
        heapq.heappush(heap, (low_count + high_count, next_id, low + high))
        next_id += 1
    return codes
