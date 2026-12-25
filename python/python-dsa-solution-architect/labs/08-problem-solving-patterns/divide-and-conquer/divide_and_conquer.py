"""Divide and conquer: the combine step decides whether splitting pays off."""

import math
from collections.abc import Sequence


def count_inversions(values: Sequence[int]) -> int:
    """Pairs out of order, a measure of how much two rankings disagree. O(n log n)."""

    def sort(items: list[int]) -> tuple[list[int], int]:
        if len(items) < 2:
            return items, 0
        left, a = sort(items[: len(items) // 2])
        right, b = sort(items[len(items) // 2 :])
        merged: list[int] = []
        i, count = 0, a + b
        for value in right:
            while i < len(left) and left[i] <= value:
                merged.append(left[i])
                i += 1
            count += len(left) - i  # everything left over is greater than value
            merged.append(value)
        return merged + left[i:], count

    return sort(list(values))[1]


def karatsuba(x: int, y: int) -> int:
    """Multiply with three half-size products instead of four. O(d^1.585)."""
    if x < 0 or y < 0:
        return karatsuba(abs(x), abs(y)) * (1 if (x < 0) == (y < 0) else -1)
    if x < 2**32 or y < 2**32:
        return x * y
    shift = max(x.bit_length(), y.bit_length()) // 2
    mask = (1 << shift) - 1
    low = karatsuba(x & mask, y & mask)
    high = karatsuba(x >> shift, y >> shift)
    cross = karatsuba((x & mask) + (x >> shift), (y & mask) + (y >> shift)) - low - high
    return (high << 2 * shift) + (cross << shift) + low


def closest_pair(points: Sequence[tuple[float, float]]) -> float:
    """Smallest distance between two points. O(n log^2 n)."""
    if len(points) < 2:
        raise ValueError("need at least two points")

    def solve(by_x: list[tuple[float, float]]) -> float:
        if len(by_x) < 2:
            return math.inf
        middle = len(by_x) // 2
        divider = by_x[middle][0]
        best = min(solve(by_x[:middle]), solve(by_x[middle:]))
        strip = sorted((p for p in by_x if abs(p[0] - divider) < best), key=lambda p: p[1])
        for i, point in enumerate(strip):
            for other in strip[i + 1 :]:
                if other[1] - point[1] >= best:
                    break
                best = min(best, math.dist(point, other))
        return best

    return solve(sorted(points))
