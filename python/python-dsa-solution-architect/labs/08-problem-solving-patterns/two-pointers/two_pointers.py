"""Two pointers: replace a nested loop when moving one end can only help or hurt."""

from collections.abc import Sequence


def three_sum(values: Sequence[int], target: int = 0) -> list[tuple[int, int, int]]:
    """Unique value triplets that add to ``target``. O(n^2) time."""
    ordered = sorted(values)
    result: list[tuple[int, int, int]] = []
    for i, first in enumerate(ordered):
        if i and first == ordered[i - 1]:
            continue
        left, right = i + 1, len(ordered) - 1
        while left < right:
            total = first + ordered[left] + ordered[right]
            if total < target:
                left += 1
            elif total > target:
                right -= 1
            else:
                result.append((first, ordered[left], ordered[right]))
                left += 1
                while left < right and ordered[left] == ordered[left - 1]:
                    left += 1
    return result


def largest_container(heights: Sequence[int]) -> int:
    """Largest water area between two walls. O(n): moving the taller wall can never help."""
    left, right, best = 0, len(heights) - 1, 0
    while left < right:
        best = max(best, (right - left) * min(heights[left], heights[right]))
        if heights[left] < heights[right]:
            left += 1
        else:
            right -= 1
    return best


def deduplicate_sorted(values: list[int]) -> int:
    """Compact unique values to the front in place; return how many. O(n), O(1) space."""
    write = 0
    for value in values:
        if write == 0 or value != values[write - 1]:
            values[write] = value
            write += 1
    return write
