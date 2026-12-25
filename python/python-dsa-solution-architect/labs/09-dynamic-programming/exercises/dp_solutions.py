"""Solutions to the level 9 exercises (problem statements are in the level README)."""

import math
from collections.abc import Sequence


def max_non_adjacent_sum(values: Sequence[int]) -> int:
    """Best sum without taking neighbors ("house robber"). O(n) time, O(1) space."""
    skip = take = 0
    for value in values:
        skip, take = max(skip, take), skip + value
    return max(skip, take)


def can_split_evenly(loads: Sequence[int]) -> bool:
    """Whether non-negative loads divide into two equal halves. A big int is the bitset."""
    if any(load < 0 for load in loads):
        raise ValueError("loads must be non-negative")
    total = sum(loads)
    reachable = 1
    for load in loads:
        reachable |= reachable << load
    return total % 2 == 0 and bool(reachable >> total // 2 & 1)


def max_profit_with_cooldown(prices: Sequence[int]) -> int:
    """State machine: holding, just sold, or resting one day after each sale. O(n)."""
    holding, sold, resting = -math.inf, -math.inf, 0.0
    for price in prices:
        holding, sold, resting = (
            max(holding, resting - price),
            holding + price,
            max(resting, sold),
        )
    return int(max(sold, resting))
