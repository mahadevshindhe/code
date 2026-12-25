"""String techniques that avoid quadratic concatenation and slicing."""

from collections import Counter
from itertools import groupby


def are_anagrams(first: str, second: str) -> bool:
    """O(n) time, O(alphabet) space."""
    return Counter(first) == Counter(second)


def run_length_encode(text: str) -> list[tuple[str, int]]:
    """O(n). Pays off only when runs are long, e.g. sparse columns in a column store."""
    return [(char, sum(1 for _ in run)) for char, run in groupby(text)]


def run_length_decode(runs: list[tuple[str, int]]) -> str:
    return "".join(char * count for char, count in runs)


def longest_palindrome(text: str) -> str:
    """Expand around each of the 2n-1 centres. O(n^2) time, O(1) extra space."""
    start, length = 0, 0
    for centre in range(2 * len(text) - 1):
        left = centre // 2
        right = left + centre % 2
        while left >= 0 and right < len(text) and text[left] == text[right]:
            left, right = left - 1, right + 1
        if right - left - 1 > length:
            start, length = left + 1, right - left - 1
    return text[start : start + length]
