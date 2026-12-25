"""Bit techniques and a compact bitmap index."""

from collections.abc import Iterable, Iterator
from functools import reduce
from operator import xor


def is_power_of_two(n: int) -> bool:
    """A power of two has one set bit, and ``n & (n - 1)`` clears the lowest."""
    return n > 0 and n & (n - 1) == 0


def unpaired(values: Iterable[int]) -> int:
    """The value occurring once when all others occur twice; pairs cancel under XOR. O(1) space."""
    return reduce(xor, values, 0)


def submasks(mask: int) -> Iterator[int]:
    """Every subset of a bitmask from full to empty. Over all n-bit masks, 3^n steps in total."""
    subset = mask
    while subset:
        yield subset
        subset = (subset - 1) & mask
    yield 0


class BitmapIndex:
    """One bitmap per column value: filters become bitwise AND/OR over whole columns.

    Excellent for low-cardinality analytics columns (status, region). High cardinality wastes
    space without compression such as Roaring.
    """

    def __init__(self) -> None:
        self._bitmaps: dict[tuple[str, str], int] = {}

    def add(self, row_id: int, **columns: str) -> None:
        for column in columns.items():
            self._bitmaps[column] = self._bitmaps.get(column, 0) | 1 << row_id

    def where(self, **conditions: str) -> list[int]:
        """Row ids matching every condition."""
        if not conditions:
            raise ValueError("at least one condition is required")
        bits = reduce(lambda a, b: a & b, (self._bitmaps.get(c, 0) for c in conditions.items()))
        rows = []
        while bits:
            lowest = bits & -bits
            rows.append(lowest.bit_length() - 1)
            bits ^= lowest
        return rows
