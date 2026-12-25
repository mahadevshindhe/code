"""Solutions to the level 12 exercises (problem statements are in the level README)."""

import asyncio
import math
from collections.abc import Awaitable, Callable, Sequence
from typing import TypeVar

R = TypeVar("R")


def percentile(samples: Sequence[float], p: float) -> float:
    """Nearest-rank percentile, an actually observed value. Averages hide tail latency."""
    if not samples or not 0 < p <= 100:
        raise ValueError("need samples and 0 < p <= 100")
    return sorted(samples)[math.ceil(p / 100 * len(samples)) - 1]


def amdahl_speedup(parallel_fraction: float, workers: int) -> float:
    """Speedup limit: the serial part dominates however many workers you add."""
    if not 0 <= parallel_fraction <= 1 or workers < 1:
        raise ValueError("need 0 <= parallel_fraction <= 1 and workers >= 1")
    return 1 / ((1 - parallel_fraction) + parallel_fraction / workers)


async def hedged(call: Callable[[], Awaitable[R]], delay: float) -> R:
    """Send a second request if the first is slow, and take whichever succeeds first.

    Set ``delay`` near p95 for about 5% extra load. Only for idempotent calls.
    """

    async def run() -> R:
        return await call()

    tasks = [asyncio.create_task(run())]
    try:
        done, _ = await asyncio.wait(tasks, timeout=delay)
        if not done:
            tasks.append(asyncio.create_task(run()))
        for next_done in asyncio.as_completed(tasks):
            try:
                return await next_done
            except Exception as error:
                failure = error
        raise failure
    finally:
        for task in tasks:
            task.cancel()
