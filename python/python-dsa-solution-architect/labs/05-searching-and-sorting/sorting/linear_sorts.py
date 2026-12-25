"""Sorts that beat n log n by exploiting key structure instead of comparing."""

from collections.abc import Sequence


def counting_sort(values: Sequence[int]) -> list[int]:
    """O(n + range) time and space; only sensible when the range is comparable to n."""
    if not values:
        return []
    low = min(values)
    counts = [0] * (max(values) - low + 1)
    for value in values:
        counts[value - low] += 1
    return [low + offset for offset, count in enumerate(counts) for _ in range(count)]


def radix_sort(values: Sequence[int]) -> list[int]:
    """LSD radix sort, one byte per pass. O(n * bytes). Negative values are shifted first."""
    if not values:
        return []
    low = min(values)
    result = [value - low for value in values]
    for shift in range(0, max(result).bit_length(), 8):
        buckets: list[list[int]] = [[] for _ in range(256)]
        for value in result:
            buckets[value >> shift & 0xFF].append(value)
        result = [value for bucket in buckets for value in bucket]
    return [value + low for value in result]


def bucket_sort(values: Sequence[float]) -> list[float]:
    """O(n) expected for uniformly distributed values; skew piles them into one bucket."""
    if not values:
        return []
    low, high = min(values), max(values)
    if low == high:
        return list(values)
    buckets: list[list[float]] = [[] for _ in values]
    for value in values:
        buckets[int((value - low) / (high - low) * (len(values) - 1))].append(value)
    return [value for bucket in buckets for value in sorted(bucket)]
