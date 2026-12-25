"""One problem, three complexities: does any pair sum to ``target``?

Each version returns ``(answer, basic operations)`` so growth can be verified, not just claimed.
"""

from collections.abc import Sequence


def pair_brute_force(values: Sequence[int], target: int) -> tuple[bool, int]:
    """O(n^2) time, O(1) space."""
    operations = 0
    for i, first in enumerate(values):
        for j in range(i + 1, len(values)):
            operations += 1
            if first + values[j] == target:
                return True, operations
    return False, operations


def pair_two_pointers(ordered: Sequence[int], target: int) -> tuple[bool, int]:
    """O(n) time, O(1) space, but the input must already be sorted."""
    left, right, operations = 0, len(ordered) - 1, 0
    while left < right:
        operations += 1
        total = ordered[left] + ordered[right]
        if total == target:
            return True, operations
        if total < target:
            left += 1
        else:
            right -= 1
    return False, operations


def pair_hash_set(values: Sequence[int], target: int) -> tuple[bool, int]:
    """O(n) expected time, O(n) space."""
    seen: set[int] = set()
    for operations, value in enumerate(values, start=1):
        if target - value in seen:
            return True, operations
        seen.add(value)
    return False, len(values)
