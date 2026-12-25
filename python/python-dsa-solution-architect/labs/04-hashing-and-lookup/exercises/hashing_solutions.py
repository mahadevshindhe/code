"""Solutions to the level 4 exercises (problem statements are in the level README)."""

from collections.abc import Iterable, Sequence

from collections_idioms import group_by


def two_sum(values: Sequence[int], target: int) -> tuple[int, int] | None:
    """Return indexes of two values adding to ``target``. O(n) expected."""
    seen: dict[int, int] = {}
    for i, value in enumerate(values):
        if target - value in seen:
            return seen[target - value], i
        seen[value] = i
    return None


def group_anagrams(words: Iterable[str]) -> list[list[str]]:
    """Canonical form as the hash key. O(n * w log w)."""
    return list(group_by(words, key=lambda word: "".join(sorted(word))).values())


def longest_consecutive_run(values: Iterable[int]) -> int:
    """Length of the longest run of consecutive integers. O(n): only run starts are walked."""
    present = set(values)
    best = 0
    for value in present:
        if value - 1 not in present:
            end = value
            while end + 1 in present:
                end += 1
            best = max(best, end - value + 1)
    return best
