import random
from itertools import combinations, permutations

import pytest
from classic_dp import (
    edit_distance,
    knapsack,
    longest_common_subsequence,
    longest_increasing_subsequence,
)
from dp_fundamentals import (
    cheapest_grid_path,
    climbing_ways,
    coin_change_memo,
    coin_change_table,
)
from dp_optimization import (
    best_weighted_schedule,
    knapsack_value,
    matrix_chain_cost,
    shortest_tour,
)
from dp_solutions import can_split_evenly, max_non_adjacent_sum, max_profit_with_cooldown


def subsets(items: list[int]) -> list[tuple[int, ...]]:
    return [c for size in range(len(items) + 1) for c in combinations(items, size)]


def test_fundamentals() -> None:
    for solve in (coin_change_memo, coin_change_table):
        assert solve([1, 5, 10, 25], 63) == 6
        assert solve([1, 3, 4], 6) == 2  # greedy would answer 3
        assert solve([2], 3) is None
        assert solve([], 0) == 0
        with pytest.raises(ValueError):
            solve([0], 1)
    assert [climbing_ways(n) for n in range(6)] == [1, 1, 2, 3, 5, 8]
    assert cheapest_grid_path([[1, 3, 1], [1, 5, 1], [4, 2, 1]]) == 7
    with pytest.raises(ValueError):
        cheapest_grid_path([])


def test_knapsack_matches_brute_force() -> None:
    rng = random.Random(1)
    for _ in range(100):
        items = [(rng.randrange(8), rng.randrange(20)) for _ in range(rng.randrange(8))]
        capacity = rng.randrange(20)
        best = max(
            sum(items[i][1] for i in chosen)
            for chosen in subsets(list(range(len(items))))
            if sum(items[i][0] for i in chosen) <= capacity
        )
        value, chosen = knapsack(items, capacity)
        assert value == best == knapsack_value(items, capacity)
        assert sum(items[i][1] for i in chosen) == best
        assert sum(items[i][0] for i in chosen) <= capacity


def test_sequences() -> None:
    assert "".join(longest_common_subsequence("AGGTAB", "GXTXAYB")) == "GTAB"
    assert longest_common_subsequence("", "a") == []
    assert edit_distance("kitten", "sitting") == 3
    assert edit_distance("", "abc") == 3 == edit_distance("abc", "")
    rng = random.Random(2)
    for _ in range(100):
        values = [rng.randrange(10) for _ in range(rng.randrange(9))]
        rising = [s for s in subsets(values) if all(a < b for a, b in zip(s, s[1:]))]
        found = tuple(longest_increasing_subsequence(values))
        assert found in rising and len(found) == max(map(len, rising))


def test_optimization_matches_brute_force() -> None:
    rng = random.Random(3)
    for _ in range(100):
        starts = [rng.randrange(10) for _ in range(rng.randrange(7))]
        jobs = [(s, s + rng.randint(1, 5), rng.randrange(1, 9)) for s in starts]
        expected = max(
            sum(job[2] for job in chosen)
            for size in range(len(jobs) + 1)
            for chosen in combinations(jobs, size)
            if all(a[1] <= b[0] or b[1] <= a[0] for a, b in combinations(chosen, 2))
        )
        assert best_weighted_schedule(jobs) == expected
        n = rng.randint(2, 6)
        distance = [[rng.randrange(1, 50) for _ in range(n)] for _ in range(n)]
        tours = ((0, *order, 0) for order in permutations(range(1, n)))
        assert shortest_tour(distance) == min(
            sum(distance[a][b] for a, b in zip(tour, tour[1:])) for tour in tours
        )
    assert matrix_chain_cost([40, 20, 30, 10, 30]) == 26_000
    assert matrix_chain_cost([5, 6]) == 0 == matrix_chain_cost([])
    assert shortest_tour([[0]]) == 0


def test_exercises() -> None:
    assert max_non_adjacent_sum([2, 7, 9, 3, 1]) == 12
    assert max_non_adjacent_sum([]) == 0
    assert can_split_evenly([1, 5, 11, 5]) and not can_split_evenly([1, 2, 5])
    assert can_split_evenly([])
    assert max_profit_with_cooldown([1, 2, 3, 0, 2]) == 3
    assert max_profit_with_cooldown([3, 1]) == max_profit_with_cooldown([]) == 0
