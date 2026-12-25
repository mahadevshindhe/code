"""Find the hot spot before optimizing anything."""

import cProfile
import io
import pstats
from collections.abc import Callable, Iterator
from contextlib import contextmanager
from typing import TypeVar

T = TypeVar("T")


def profile(func: Callable[[], T], limit: int = 10) -> tuple[T, str]:
    """Run ``func`` and return its result with a report sorted by cumulative time.

    cProfile inflates code that makes many small calls. For a live process, use a sampling
    profiler such as py-spy instead.
    """
    profiler = cProfile.Profile()
    result = profiler.runcall(func)
    output = io.StringIO()
    pstats.Stats(profiler, stream=output).sort_stats("cumulative").print_stats(limit)
    return result, output.getvalue()


@contextmanager
def profile_to(path: str) -> Iterator[None]:
    """Save a profile of the block for a viewer such as snakeviz."""
    with cProfile.Profile() as profiler:
        try:
            yield
        finally:
            profiler.dump_stats(path)


def slow_unique(items: list[int]) -> list[int]:
    """Deliberate hot spot: list membership makes this O(n^2)."""
    seen: list[int] = []
    for item in items:
        if item not in seen:
            seen.append(item)
    return seen


def fast_unique(items: list[int]) -> list[int]:
    """The fix, once profiling has pointed here: O(n), and order is kept."""
    return list(dict.fromkeys(items))


if __name__ == "__main__":
    data = list(range(3_000)) * 2
    for candidate in (slow_unique, fast_unique):
        print(profile(lambda f=candidate: f(data), limit=5)[1])  # type: ignore[misc]
