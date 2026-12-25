"""The same recurrence solved top-down, bottom-up and with minimal state."""

import math
from collections.abc import Sequence
from functools import cache


def coin_change_memo(coins: Sequence[int], amount: int) -> int | None:
    """Top-down: mirrors the recurrence and visits only reachable states.

    O(amount * coins). Recursion depth grows with amount / min(coin), so keep amounts small.
    """
    _validate(coins, amount)

    @cache
    def fewest(remaining: int) -> float:
        if remaining == 0:
            return 0
        return min((1 + fewest(remaining - c) for c in coins if c <= remaining), default=math.inf)

    result = fewest(amount)
    return None if result == math.inf else int(result)


def coin_change_table(coins: Sequence[int], amount: int) -> int | None:
    """Bottom-up: same complexity, no recursion limit, but computes every state."""
    _validate(coins, amount)
    fewest: list[float] = [0] + [math.inf] * amount
    for total in range(1, amount + 1):
        for coin in coins:
            if coin <= total:
                fewest[total] = min(fewest[total], fewest[total - coin] + 1)
    result = fewest[amount]
    return None if result == math.inf else int(result)


def _validate(coins: Sequence[int], amount: int) -> None:
    if amount < 0 or any(coin <= 0 for coin in coins):
        raise ValueError("amount must be >= 0 and coins positive")


def climbing_ways(steps: int) -> int:
    """Ways to climb taking 1 or 2 steps. Only two states matter: O(n) time, O(1) space."""
    previous, current = 0, 1
    for _ in range(steps):
        previous, current = current, previous + current
    return current


def cheapest_grid_path(grid: Sequence[Sequence[int]]) -> int:
    """Cheapest path moving right or down. O(rows * columns) time, one row of space."""
    if not grid or not grid[0]:
        raise ValueError("grid must not be empty")
    best: list[float] = [0] + [math.inf] * (len(grid[0]) - 1)
    for row in grid:
        best[0] += row[0]
        for column in range(1, len(row)):
            best[column] = min(best[column], best[column - 1]) + row[column]
    return int(best[-1])
