"""Estimate the growth exponent of code from measurements."""

import math
import random
import time
from collections.abc import Callable, Sequence
from functools import partial


def growth_exponent(sizes: Sequence[int], costs: Sequence[float]) -> float:
    """Fit ``cost = c * n^p`` by least squares in log-log space and return ``p``.

    Use operation counts where possible; timings add noise. Log factors show up as p slightly
    above the polynomial degree.
    """
    if len(sizes) != len(costs) or len(sizes) < 2:
        raise ValueError("need at least two (size, cost) pairs")
    xs, ys = [math.log(n) for n in sizes], [math.log(c) for c in costs]
    mean_x, mean_y = sum(xs) / len(xs), sum(ys) / len(ys)
    covariance = sum((x - mean_x) * (y - mean_y) for x, y in zip(xs, ys, strict=True))
    return covariance / sum((x - mean_x) ** 2 for x in xs)


def best_time(func: Callable[[], object], repeats: int = 5) -> float:
    """Return the fastest run; the minimum is the least disturbed by other processes."""
    best = math.inf
    for _ in range(repeats):
        start = time.perf_counter()
        func()
        best = min(best, time.perf_counter() - start)
    return best


if __name__ == "__main__":
    sizes = [20_000, 40_000, 80_000, 160_000]
    inputs = [random.Random(0).sample(range(n), n) for n in sizes]
    timings = [best_time(partial(sorted, values)) for values in inputs]
    print(f"sorted() measured exponent: {growth_exponent(sizes, timings):.2f}")
