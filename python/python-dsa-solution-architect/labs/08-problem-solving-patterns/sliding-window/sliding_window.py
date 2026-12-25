"""Sliding window: maintain a summary of a contiguous range instead of recomputing it."""

from collections import Counter
from collections.abc import Sequence


def max_window_sum(values: Sequence[float], window: int) -> float:
    """Largest sum of ``window`` consecutive values, e.g. peak load. O(n)."""
    if not 1 <= window <= len(values):
        raise ValueError("window must be between 1 and len(values)")
    current = best = sum(values[:window])
    for i in range(window, len(values)):
        current += values[i] - values[i - window]
        best = max(best, current)
    return best


def longest_unique_substring(text: str) -> int:
    """Length of the longest run without repeats. O(n)."""
    last_seen: dict[str, int] = {}
    start = best = 0
    for i, char in enumerate(text):
        start = max(start, last_seen.get(char, -1) + 1)
        last_seen[char] = i
        best = max(best, i - start + 1)
    return best


def minimum_window(text: str, required: str) -> str:
    """Shortest substring containing ``required`` with multiplicity, or "". O(n)."""
    if not required:
        return ""
    need = Counter(required)
    missing, start, best = len(required), 0, ""
    for end, char in enumerate(text, start=1):
        missing -= need[char] > 0
        need[char] -= 1
        while missing == 0:
            if not best or end - start < len(best):
                best = text[start:end]
            need[text[start]] += 1
            missing += need[text[start]] > 0
            start += 1
    return best
