"""A small benchmark harness that reports spread, not just one number."""

import gc
import statistics
import time
from collections.abc import Callable, Mapping
from dataclasses import dataclass


@dataclass(frozen=True)
class Result:
    name: str
    best: float
    median: float
    spread: float  # (slowest - fastest) / median; above roughly 0.2 means distrust the run

    def __str__(self) -> str:
        return f"{self.name:32} {self.best:>10.3e}s {self.median:>10.3e}s {self.spread:>7.0%}"


def benchmark(
    name: str, func: Callable[[], object], repeats: int = 7, min_seconds: float = 0.02
) -> Result:
    """Time ``func`` per call, looping until each sample lasts ``min_seconds``.

    The garbage collector is off while timing so that a collection does not land in one sample.
    """
    if repeats < 1:
        raise ValueError("repeats must be at least 1")

    def sample(loops: int) -> float:
        start = time.perf_counter()
        for _ in range(loops):
            func()
        return time.perf_counter() - start

    gc_was_enabled = gc.isenabled()
    gc.disable()
    try:
        loops = 1
        while sample(loops) < min_seconds:
            loops *= 2
        times = [sample(loops) / loops for _ in range(repeats)]
    finally:
        if gc_was_enabled:
            gc.enable()
    median = statistics.median(times)
    return Result(name, min(times), median, (max(times) - min(times)) / median)


def compare(candidates: Mapping[str, Callable[[], object]]) -> list[Result]:
    """Benchmark each candidate, print a table and return results fastest first."""
    results = sorted((benchmark(n, f) for n, f in candidates.items()), key=lambda r: r.median)
    print(f"{'':32} {'best':>11} {'median':>11} {'spread':>7}")
    for result in results:
        print(result)
    return results
