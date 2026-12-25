"""Shrinking the state space, and choosing better states."""

import math
from bisect import bisect_right
from collections.abc import Sequence


def knapsack_value(items: Sequence[tuple[int, int]], capacity: int) -> int:
    """0/1 knapsack value in O(capacity) space, giving up reconstruction of the choice."""
    best = [0] * (capacity + 1)
    for weight, value in items:
        for c in range(capacity, weight - 1, -1):  # downwards, so each item is used once
            best[c] = max(best[c], best[c - weight] + value)
    return best[capacity]


def best_weighted_schedule(jobs: Sequence[tuple[int, int, int]]) -> int:
    """Best total value of non-overlapping ``(start, end, value)`` jobs.

    Binary search replaces the inner loop: O(n log n) rather than O(n^2).
    """
    ordered = sorted(jobs, key=lambda job: job[1])
    ends = [end for _, end, _ in ordered]
    best = [0]
    for i, (start, _, value) in enumerate(ordered):
        best.append(max(best[i], best[bisect_right(ends, start, 0, i)] + value))
    return best[-1]


def matrix_chain_cost(dimensions: Sequence[int]) -> int:
    """Fewest multiplications for a chain where matrix i is dims[i] x dims[i+1]. O(n^3).

    Interval DP; join-order optimization in databases has the same shape.
    """
    n = len(dimensions) - 1
    cost = [[0] * n for _ in range(n)]
    for length in range(2, n + 1):
        for i in range(n - length + 1):
            j = i + length - 1
            cost[i][j] = min(
                cost[i][k] + cost[k + 1][j] + dimensions[i] * dimensions[k + 1] * dimensions[j + 1]
                for k in range(i, j)
            )
    return cost[0][n - 1] if n > 0 else 0


def shortest_tour(distance: Sequence[Sequence[float]]) -> float:
    """Travelling salesman by Held-Karp bitmask DP. O(2^n n^2): exact up to about 18 cities."""
    n = len(distance)
    if n < 2:
        return 0
    # best[mask][last]: cheapest path from 0 through the cities in mask, ending at last
    best = [[math.inf] * n for _ in range(1 << n)]
    best[1][0] = 0
    for mask in range(1, 1 << n, 2):  # city 0 is always included
        for last in range(n):
            if best[mask][last] == math.inf:
                continue
            for city in range(1, n):
                if not mask & 1 << city:
                    extended = mask | 1 << city
                    cost = best[mask][last] + distance[last][city]
                    best[extended][city] = min(best[extended][city], cost)
    return min(best[-1][last] + distance[last][0] for last in range(1, n))
