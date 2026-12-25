"""Solutions to the level 8 exercises (problem statements are in the level README)."""

from collections import Counter
from collections.abc import Sequence


def trapped_water(heights: Sequence[int]) -> int:
    """Two pointers: the lower side's own maximum decides the water level. O(n), O(1) space."""
    left, right = 0, len(heights) - 1
    left_max = right_max = total = 0
    while left < right:
        if heights[left] < heights[right]:
            left_max = max(left_max, heights[left])
            total += left_max - heights[left]
            left += 1
        else:
            right_max = max(right_max, heights[right])
            total += right_max - heights[right]
            right -= 1
    return total


def slots_with_cooldown(tasks: Sequence[str], cooldown: int) -> int:
    """Greedy: fewest slots when equal tasks need ``cooldown`` slots between them. O(n)."""
    if not tasks:
        return 0
    counts = Counter(tasks).values()
    peak = max(counts)
    ties = sum(count == peak for count in counts)
    return max(len(tasks), (peak - 1) * (cooldown + 1) + ties)


def split_into_words(text: str, words: set[str]) -> list[str]:
    """Backtracking: every way to split text into dictionary words, joined by spaces."""
    result: list[str] = []

    def extend(start: int, chosen: list[str]) -> None:
        if start == len(text):
            result.append(" ".join(chosen))
            return
        for end in range(start + 1, len(text) + 1):
            if text[start:end] in words:
                extend(end, [*chosen, text[start:end]])

    extend(0, [])
    return result
