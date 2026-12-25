"""Classic dynamic programs that also recover the solution, not just its value."""

from bisect import bisect_left
from collections.abc import Sequence


def knapsack(items: Sequence[tuple[int, int]], capacity: int) -> tuple[int, list[int]]:
    """0/1 knapsack over ``(weight, value)``; returns best value and chosen indexes.

    O(n * capacity) is pseudo-polynomial: it is exponential in the bits of ``capacity``.
    """
    if capacity < 0 or any(weight < 0 for weight, _ in items):
        raise ValueError("capacity and weights must be non-negative")
    table = [[0] * (capacity + 1)]
    for weight, value in items:
        above = table[-1]
        table.append(
            [
                max(above[c], above[c - weight] + value) if weight <= c else above[c]
                for c in range(capacity + 1)
            ]
        )
    chosen, remaining = [], capacity
    for i in range(len(items), 0, -1):
        if table[i][remaining] != table[i - 1][remaining]:
            chosen.append(i - 1)
            remaining -= items[i - 1][0]
    return table[-1][capacity], chosen[::-1]


def longest_common_subsequence(a: Sequence[str], b: Sequence[str]) -> list[str]:
    """The core of line-based diff. O(len(a) * len(b)) time and space."""
    table = [[0] * (len(b) + 1) for _ in range(len(a) + 1)]
    for i, x in enumerate(a, start=1):
        for j, y in enumerate(b, start=1):
            table[i][j] = (
                table[i - 1][j - 1] + 1 if x == y else max(table[i - 1][j], table[i][j - 1])
            )
    result, i, j = [], len(a), len(b)
    while i and j:
        if a[i - 1] == b[j - 1]:
            result.append(a[i - 1])
            i, j = i - 1, j - 1
        elif table[i - 1][j] >= table[i][j - 1]:
            i -= 1
        else:
            j -= 1
    return result[::-1]


def edit_distance(a: str, b: str) -> int:
    """Levenshtein distance. O(len(a) * len(b)) time, one row of space."""
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, start=1):
        diagonal, row[0] = row[0], i
        for j, y in enumerate(b, start=1):
            cost = min(row[j] + 1, row[j - 1] + 1, diagonal + (x != y))
            diagonal, row[j] = row[j], cost
    return row[-1]


def longest_increasing_subsequence(values: Sequence[int]) -> list[int]:
    """Strictly increasing. Patience sorting with back-pointers, O(n log n)."""
    tails: list[int] = []  # smallest possible last value for each length
    tail_index: list[int] = []
    previous: list[int] = []
    for i, value in enumerate(values):
        length = bisect_left(tails, value)
        previous.append(tail_index[length - 1] if length else -1)
        if length == len(tails):
            tails.append(value)
            tail_index.append(i)
        else:
            tails[length], tail_index[length] = value, i
    result, i = [], tail_index[-1] if tail_index else -1
    while i >= 0:
        result.append(values[i])
        i = previous[i]
    return result[::-1]
