"""What a million small records cost in different layouts."""

import gc
import tracemalloc
from array import array
from collections.abc import Callable
from dataclasses import dataclass


@dataclass
class PlainPoint:
    x: float
    y: float


@dataclass(slots=True)
class SlottedPoint:
    x: float
    y: float


def allocated_bytes(build: Callable[[], object]) -> int:
    """Bytes still held by whatever ``build`` returns, as seen by tracemalloc."""
    gc.collect()  # empties free lists; tracemalloc cannot see objects recycled from them
    tracemalloc.start()
    try:
        before = tracemalloc.get_traced_memory()[0]
        kept = build()
        after = tracemalloc.get_traced_memory()[0]
        del kept
        return after - before
    finally:
        tracemalloc.stop()


def bytes_per_point(n: int = 10_000) -> dict[str, float]:
    """Compare layouts for ``n`` two-float records.

    ``array`` packs raw doubles: smallest and cache-friendly, but values are boxed on access.
    """
    layouts: dict[str, Callable[[], object]] = {
        "dict": lambda: [{"x": float(i), "y": float(i)} for i in range(n)],
        "dataclass": lambda: [PlainPoint(float(i), float(i)) for i in range(n)],
        "slots": lambda: [SlottedPoint(float(i), float(i)) for i in range(n)],
        "tuple": lambda: [(float(i), float(i)) for i in range(n)],
        "array": lambda: array("d", (float(i) for i in range(2 * n))),
    }
    return {name: allocated_bytes(build) / n for name, build in layouts.items()}


if __name__ == "__main__":
    for layout, size in bytes_per_point().items():
        print(f"{layout:10} {size:7.1f} bytes per point")
