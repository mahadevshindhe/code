"""Probabilistic sketches: bounded memory for unbounded streams, in exchange for bounded error."""

import math
import random
from collections.abc import Iterable
from typing import TypeVar

from stable_hash import stable_hash

T = TypeVar("T")


def reservoir_sample(items: Iterable[T], size: int, rng: random.Random) -> list[T]:
    """Uniform sample from a stream of unknown length. O(n) time, O(size) space."""
    sample: list[T] = []
    for i, item in enumerate(items):
        if i < size:
            sample.append(item)
        elif (slot := rng.randint(0, i)) < size:
            sample[slot] = item
    return sample


class CountMinSketch:
    """Frequency estimates that never undercount.

    Overcounts by at most ``epsilon * total`` with probability ``1 - delta``. Finds heavy
    hitters; useless for rare items.
    """

    def __init__(self, epsilon: float = 0.001, delta: float = 0.01) -> None:
        if not (0 < epsilon < 1 and 0 < delta < 1):
            raise ValueError("epsilon and delta must be between 0 and 1")
        self._width = math.ceil(math.e / epsilon)
        self._rows = [[0] * self._width for _ in range(math.ceil(math.log(1 / delta)))]

    def add(self, item: str, count: int = 1) -> None:
        for seed, row in enumerate(self._rows):
            row[stable_hash(item, seed) % self._width] += count

    def estimate(self, item: str) -> int:
        return min(
            row[stable_hash(item, seed) % self._width] for seed, row in enumerate(self._rows)
        )


class HyperLogLog:
    """Distinct count with standard error 1.04 / sqrt(2^precision).

    Precision 14 uses 16 KiB for about 0.8% error at any cardinality. Merging sketches equals
    sketching the union, so shards can be counted independently.
    """

    def __init__(self, precision: int = 14) -> None:
        if not 7 <= precision <= 18:
            raise ValueError("precision must be between 7 and 18")
        self.precision = precision
        self._registers = bytearray(1 << precision)

    def add(self, item: str) -> None:
        hashed = stable_hash(item)
        remaining_bits = 64 - self.precision
        register = hashed >> remaining_bits
        rank = remaining_bits - (hashed & (1 << remaining_bits) - 1).bit_length() + 1
        self._registers[register] = max(self._registers[register], rank)

    def merge(self, other: "HyperLogLog") -> None:
        if self.precision != other.precision:
            raise ValueError("precision must match")
        self._registers = bytearray(map(max, self._registers, other._registers))

    def count(self) -> int:
        m = len(self._registers)
        estimate = 0.7213 / (1 + 1.079 / m) * m * m / sum(2.0**-r for r in self._registers)
        empty = self._registers.count(0)
        if estimate <= 2.5 * m and empty:
            estimate = m * math.log(m / empty)  # linear counting is better at low cardinality
        return round(estimate)
