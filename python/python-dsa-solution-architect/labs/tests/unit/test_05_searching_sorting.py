import bisect
import random
from collections.abc import Callable
from pathlib import Path

import pytest
from binary_search import binary_search, lower_bound, search_rotated, upper_bound
from comparison_sorts import heap_sort, insertion_sort, merge_sort, quick_sort
from external_sort import external_sort
from linear_sorts import bucket_sort, counting_sort, radix_sort
from searching_sorting_solutions import kth_smallest, merge_intervals, minimum_capacity

SORTS = [
    insertion_sort,
    merge_sort,
    quick_sort,
    heap_sort,
    counting_sort,
    radix_sort,
    bucket_sort,
]


@pytest.mark.parametrize("sort", SORTS)
def test_sorts(sort: Callable[[list[int]], list[int]]) -> None:
    rng = random.Random(1)
    cases = [[], [1], [2, 1], [5] * 50, list(range(300)), list(range(300, 0, -1))]
    cases += [[rng.randint(-500, 500) for _ in range(rng.randrange(200))] for _ in range(30)]
    for case in cases:
        original = case[:]
        assert sort(case) == sorted(case)
        assert case == original


class Keyed:
    def __init__(self, key: int, label: int) -> None:
        self.key, self.label = key, label

    def __lt__(self, other: "Keyed") -> bool:
        return self.key < other.key


@pytest.mark.parametrize("sort", [insertion_sort, merge_sort])
def test_stable_sorts(sort: Callable[[list[Keyed]], list[Keyed]]) -> None:
    items = [Keyed(random.Random(i).randrange(5), i) for i in range(100)]
    assert sort(items) == sorted(items)


def test_quick_sort_handles_large_uniform_input() -> None:
    assert quick_sort([7] * 100_000) == [7] * 100_000


def test_bounds_match_bisect() -> None:
    values = sorted(random.Random(2).choices(range(50), k=60))
    for target in range(-1, 52):
        assert lower_bound(values, target) == bisect.bisect_left(values, target)
        assert upper_bound(values, target) == bisect.bisect_right(values, target)
        found = binary_search(values, target)
        assert found == (values.index(target) if target in values else None)
    assert binary_search([], 1) is None


def test_search_rotated() -> None:
    for size in range(6):
        base = list(range(0, 2 * size, 2))
        for shift in range(max(size, 1)):
            values = base[shift:] + base[:shift]
            for target in range(-1, 2 * size + 1):
                expected = values.index(target) if target in values else None
                assert search_rotated(values, target) == expected


@pytest.mark.parametrize("count", [0, 1, 7, 200])
def test_external_sort(tmp_path: Path, count: int) -> None:
    rng = random.Random(3)
    lines = [f"{rng.randrange(100)},é{i}" for i in range(count)]
    source, target = tmp_path / "in.txt", tmp_path / "out.txt"
    source.write_text("\n".join(lines), encoding="utf-8", newline="\n")  # no final newline

    def key(line: str) -> int:
        return int(line.split(",")[0])

    # 7 lines per run and 3-way merges force several passes, which must stay stable
    external_sort(source, target, key=key, max_lines_in_memory=7, fan_in=3)
    assert target.read_text(encoding="utf-8").splitlines() == sorted(lines, key=key)
    assert sorted(p.name for p in tmp_path.iterdir()) == ["in.txt", "out.txt"]


def test_external_sort_failure_keeps_target(tmp_path: Path) -> None:
    source, target = tmp_path / "in.txt", tmp_path / "out.txt"
    source.write_text("1\nnot a number\n")
    target.write_text("precious")
    with pytest.raises(ValueError):
        external_sort(source, target, key=int)
    assert target.read_text() == "precious"


def test_exercises() -> None:
    values = random.Random(4).choices(range(30), k=50)
    assert [kth_smallest(values, k) for k in range(1, 51)] == sorted(values)
    with pytest.raises(ValueError):
        kth_smallest([1], 2)
    assert merge_intervals([(8, 9), (1, 4), (2, 3), (4, 5)]) == [(1, 5), (8, 9)]
    assert minimum_capacity([1, 2, 3, 4, 5, 6, 7, 8, 9, 10], 5) == 15
    assert minimum_capacity([5], 3) == 5
