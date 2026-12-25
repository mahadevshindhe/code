"""Bloom filter: compact set membership with no false negatives."""

import math

from stable_hash import stable_hash


class BloomFilter:
    """Sized from the expected item count and target false-positive rate.

    About 9.6 bits per item at 1%. Add and lookup are O(k). Items cannot be removed, and the
    error rate climbs once ``expected_items`` is exceeded.
    """

    def __init__(self, expected_items: int, false_positive_rate: float = 0.01) -> None:
        if expected_items < 1 or not 0 < false_positive_rate < 1:
            raise ValueError("need expected_items >= 1 and 0 < false_positive_rate < 1")
        bits = -expected_items * math.log(false_positive_rate) / math.log(2) ** 2
        self.bit_count = math.ceil(bits)
        self.hash_count = max(1, round(self.bit_count / expected_items * math.log(2)))
        self._bits = bytearray((self.bit_count + 7) // 8)

    def _positions(self, item: str | bytes) -> list[int]:
        # Kirsch-Mitzenmacher: two hashes simulate k; the odd step can never be zero
        first, step = stable_hash(item), stable_hash(item, seed=1) | 1
        return [(first + i * step) % self.bit_count for i in range(self.hash_count)]

    def add(self, item: str | bytes) -> None:
        for position in self._positions(item):
            self._bits[position // 8] |= 1 << position % 8

    def __contains__(self, item: str | bytes) -> bool:
        """False means definitely absent; True means probably present."""
        return all(self._bits[p // 8] & 1 << p % 8 for p in self._positions(item))

    def union(self, other: "BloomFilter") -> "BloomFilter":
        """Merge filters built on different shards with identical parameters."""
        if (self.bit_count, self.hash_count) != (other.bit_count, other.hash_count):
            raise ValueError("filters must have the same parameters")
        merged = BloomFilter.__new__(BloomFilter)
        merged.bit_count, merged.hash_count = self.bit_count, self.hash_count
        merged._bits = bytearray(a | b for a, b in zip(self._bits, other._bits, strict=True))
        return merged
