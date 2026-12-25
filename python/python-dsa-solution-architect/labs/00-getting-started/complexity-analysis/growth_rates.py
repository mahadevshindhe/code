"""Turn Big O classes into wall-clock intuition for capacity discussions."""

import math
from collections.abc import Callable

GROWTH: dict[str, Callable[[int], float]] = {
    "O(1)": lambda n: 1,
    "O(log n)": lambda n: math.log2(n),
    "O(n)": lambda n: n,
    "O(n log n)": lambda n: n * math.log2(n),
    "O(n^2)": lambda n: n**2,
}


def estimated_seconds(complexity: str, n: int, ops_per_second: float = 1e7) -> float:
    """Estimate runtime for ``n`` items; 1e7 simple operations/s is typical of CPython."""
    if n < 1:
        raise ValueError("n must be at least 1")
    return GROWTH[complexity](n) / ops_per_second


if __name__ == "__main__":
    sizes = (1_000, 1_000_000, 1_000_000_000)
    print(f"{'':12}" + "".join(f"{n:>16,}" for n in sizes))
    for name in GROWTH:
        print(f"{name:12}" + "".join(f"{estimated_seconds(name, n):>15.3g}s" for n in sizes))
