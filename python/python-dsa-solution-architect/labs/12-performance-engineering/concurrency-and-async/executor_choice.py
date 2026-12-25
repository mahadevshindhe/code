"""Threads or processes? Measure how the GIL treats CPU-bound and I/O-bound work.

python scripts/labs.py 12-performance-engineering/concurrency-and-async/executor_choice.py
"""

import time
from collections.abc import Callable
from concurrent.futures import Executor, ProcessPoolExecutor, ThreadPoolExecutor
from typing import Any

WORKERS = 4


def cpu_bound(n: int) -> int:
    """Holds the GIL throughout, so threads take turns."""
    return sum(i * i for i in range(n))


def io_bound(seconds: float) -> float:
    """Releases the GIL while waiting, as socket and file calls do."""
    time.sleep(seconds)
    return seconds


def elapsed(executor: Executor, func: Callable[[Any], object], argument: float) -> float:
    """Wall time for one task per worker, excluding pool start-up."""
    with executor:
        list(executor.map(io_bound, [0.3] * WORKERS))  # start every worker first
        start = time.perf_counter()
        list(executor.map(func, [argument] * WORKERS))
        return time.perf_counter() - start


def report(name: str, func: Callable[[Any], object], argument: float) -> None:
    start = time.perf_counter()
    for _ in range(WORKERS):
        func(argument)
    serial = time.perf_counter() - start
    threads = elapsed(ThreadPoolExecutor(WORKERS), func, argument)
    processes = elapsed(ProcessPoolExecutor(WORKERS), func, argument)
    print(f"{name}: serial {serial:.2f}s, threads {threads:.2f}s, processes {processes:.2f}s")


if __name__ == "__main__":
    # child processes import functions by module name, so they must not come from __main__
    import executor_choice as module

    module.report("CPU", module.cpu_bound, 2_000_000)
    module.report("I/O", module.io_bound, 0.2)
