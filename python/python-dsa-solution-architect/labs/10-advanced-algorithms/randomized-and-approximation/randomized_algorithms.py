"""Randomized decisions and guaranteed approximations of NP-hard problems."""

import random
from collections.abc import Hashable, Iterable, Mapping, Set
from typing import TypeVar

N = TypeVar("N", bound=Hashable)
E = TypeVar("E", bound=Hashable)


def is_probable_prime(n: int, rounds: int = 40) -> bool:
    """Miller-Rabin. Never rejects a prime; accepts a composite with probability <= 4^-rounds."""
    if n < 4:
        return n in (2, 3)
    if n % 2 == 0:
        return False
    odd, twos = n - 1, 0
    while odd % 2 == 0:
        odd, twos = odd // 2, twos + 1
    for _ in range(rounds):
        x = pow(random.randrange(2, n - 1), odd, n)
        if x in (1, n - 1):
            continue
        for _ in range(twos - 1):
            x = x * x % n
            if x == n - 1:
                break
        else:
            return False
    return True


def vertex_cover(edges: Iterable[tuple[N, N]]) -> set[N]:
    """Cover every edge with at most twice the optimal number of nodes. O(E).

    Taking both ends works because any cover needs at least one of them.
    """
    cover: set[N] = set()
    for a, b in edges:
        if a not in cover and b not in cover:
            cover |= {a, b}
    return cover


def greedy_set_cover(universe: Set[E], subsets: Mapping[N, Set[E]]) -> list[N]:
    """Cover the universe within a factor of ln(n) + 1 of optimal, e.g. choosing regions."""
    uncovered = set(universe)
    chosen: list[N] = []
    while uncovered:
        best = max(subsets, key=lambda name: len(uncovered & subsets[name]), default=None)
        if best is None or not uncovered & subsets[best]:
            raise ValueError(f"cannot cover: {uncovered}")
        chosen.append(best)
        uncovered -= subsets[best]
    return chosen
