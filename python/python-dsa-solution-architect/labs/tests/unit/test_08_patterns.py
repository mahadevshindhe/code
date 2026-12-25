import math
import random
from itertools import combinations

import pytest
from backtracking import combinations_to_target, n_queens, solve_sudoku
from divide_and_conquer import closest_pair, count_inversions, karatsuba
from greedy import can_reach_end, huffman_codes, resources_needed, select_intervals
from pattern_solutions import slots_with_cooldown, split_into_words, trapped_water
from prefix_sums import RangeSum, apply_range_updates, count_subarrays_with_sum
from sliding_window import longest_unique_substring, max_window_sum, minimum_window
from two_pointers import deduplicate_sorted, largest_container, three_sum

RNG = random.Random(1)
SAMPLES = [[RNG.randint(-6, 6) for _ in range(RNG.randrange(12))] for _ in range(100)]


def test_two_pointers_match_brute_force() -> None:
    for values in SAMPLES:
        triples = {tuple(sorted(c)) for c in combinations(values, 3) if sum(c) == 0}
        found = three_sum(values)
        assert set(found) == triples and len(found) == len(triples)
        heights = [abs(v) for v in values]
        areas = (
            (j - i) * min(heights[i], heights[j]) for i, j in combinations(range(len(heights)), 2)
        )
        assert largest_container(heights) == max(areas, default=0)
        ordered = sorted(values)
        count = deduplicate_sorted(ordered)
        assert ordered[:count] == sorted(set(values))


def test_sliding_window_matches_brute_force() -> None:
    for values in SAMPLES:
        for window in range(1, len(values) + 1):
            sums = [sum(values[i : i + window]) for i in range(len(values) - window + 1)]
            assert max_window_sum(values, window) == max(sums)
        text = "".join("abcd"[v % 4] for v in values)
        parts = [text[i:j] for i in range(len(text)) for j in range(i + 1, len(text) + 1)]
        unique = max((len(p) for p in parts if len(set(p)) == len(p)), default=0)
        assert longest_unique_substring(text) == unique
        covering = [p for p in parts if p.count("a") >= 2 and "b" in p]
        window_text = minimum_window(text, "aab")
        assert len(window_text) == min(map(len, covering), default=0)
        assert not covering or window_text in covering
    with pytest.raises(ValueError):
        max_window_sum([], 1)


def test_prefix_sums_match_brute_force() -> None:
    for values in SAMPLES:
        index = RangeSum(values)
        spans = [(i, j) for i in range(len(values) + 1) for j in range(i, len(values) + 1)]
        assert all(index.total(i, j) == sum(values[i:j]) for i, j in spans)
        expected = sum(sum(values[i:j]) == 3 for i, j in spans if i < j)
        assert count_subarrays_with_sum(values, 3) == expected
    assert apply_range_updates(5, [(0, 3, 1), (2, 5, 2), (4, 4, 9)]) == [1, 1, 3, 2, 2]
    with pytest.raises(IndexError):
        apply_range_updates(2, [(0, 3, 1)])


def test_greedy_intervals_match_brute_force() -> None:
    rng = random.Random(2)
    for _ in range(100):
        starts = [rng.randrange(12) for _ in range(rng.randrange(8))]
        intervals = [(s, s + rng.randint(1, 5)) for s in starts]

        def compatible(chosen: tuple[tuple[int, int], ...]) -> bool:
            return all(a[1] <= b[0] or b[1] <= a[0] for a, b in combinations(chosen, 2))

        best = max(
            size
            for size in range(len(intervals) + 1)
            if any(compatible(c) for c in combinations(intervals, size))
        )
        selected = select_intervals(intervals)
        assert len(selected) == best and compatible(tuple(selected))
        peak = max((sum(a <= t < b for a, b in intervals) for t in range(20)), default=0)
        assert resources_needed(intervals) == peak


def test_greedy_misc() -> None:
    assert can_reach_end([2, 3, 1, 1, 4]) and not can_reach_end([3, 2, 1, 0, 4])
    assert huffman_codes("") == {} and huffman_codes("aaa") == {"a": "0"}
    codes = huffman_codes("abracadabra")
    assert sum(len(codes[c]) for c in "abracadabra") == 23
    assert not any(a != b and b.startswith(a) for a in codes.values() for b in codes.values())


def test_backtracking() -> None:
    assert combinations_to_target([2, 3, 6, 7], 7) == [[2, 2, 3], [7]]
    assert combinations_to_target([], 3) == []
    with pytest.raises(ValueError):
        combinations_to_target([0, 1], 2)
    assert [len(list(n_queens(n))) for n in range(1, 8)] == [1, 0, 0, 2, 10, 4, 40]


def test_sudoku() -> None:
    puzzle = "530070000600195000098000060800060003400803001700020006060000280000419005000080079"
    board = [[int(c) for c in puzzle[i : i + 9]] for i in range(0, 81, 9)]
    solved = solve_sudoku(board)
    assert solved is not None
    digits = set(range(1, 10))
    assert all(set(row) == digits for row in solved)
    assert all({row[c] for row in solved} == digits for c in range(9))
    assert all(
        {solved[r + i][c + j] for i in range(3) for j in range(3)} == digits
        for r in (0, 3, 6)
        for c in (0, 3, 6)
    )
    assert all(
        b in (0, s)
        for row, out in zip(board, solved, strict=True)
        for b, s in zip(row, out, strict=True)
    )
    board[0][2] = 1
    board[1][2] = 1
    assert solve_sudoku(board) is None


def test_divide_and_conquer() -> None:
    rng = random.Random(3)
    for values in SAMPLES:
        expected = sum(a > b for a, b in combinations(values, 2))
        assert count_inversions(values) == expected
        points = [(rng.uniform(0, 9), float(rng.randrange(9))) for _ in range(20)]
        nearest = min(math.dist(a, b) for a, b in combinations(points, 2))
        assert closest_pair(points) == nearest
        x, y = rng.getrandbits(500) - 2**499, rng.getrandbits(300)
        assert karatsuba(x, y) == x * y
    assert closest_pair([(1, 1), (1, 1)]) == 0
    with pytest.raises(ValueError):
        closest_pair([(0, 0)])


def test_exercises() -> None:
    assert trapped_water([0, 1, 0, 2, 1, 0, 1, 3, 2, 1, 2, 1]) == 6
    assert trapped_water([]) == 0
    assert slots_with_cooldown("AAABBB", 2) == 8
    assert slots_with_cooldown("AAABBB", 0) == 6
    assert slots_with_cooldown("", 2) == 0
    assert split_into_words("catsanddog", {"cat", "cats", "and", "sand", "dog"}) == [
        "cat sand dog",
        "cats and dog",
    ]
    assert split_into_words("x", set()) == []
