import pytest
from amortized_analysis import copies_for_appends
from complexity_solutions import pair_brute_force, pair_hash_set, pair_two_pointers
from empirical_complexity import best_time, growth_exponent
from master_theorem import solve


@pytest.mark.parametrize(
    ("recurrence", "expected"),
    [
        ((1, 2, 0), "Theta(log n)"),
        ((2, 2, 1), "Theta(n log n)"),
        ((2, 2, 1, 1), "Theta(n log^2 n)"),
        ((2, 2, 0), "Theta(n)"),
        ((3, 2, 1), "Theta(n^1.585)"),
        ((7, 2, 2), "Theta(n^2.807)"),
        ((1, 2, 1), "Theta(n)"),
        ((2, 2, 2, 1), "Theta(n^2 log n)"),
    ],
)
def test_master_theorem(recurrence: tuple[int, ...], expected: str) -> None:
    assert solve(*recurrence) == expected


def test_master_theorem_rejects_invalid() -> None:
    with pytest.raises(ValueError):
        solve(1, 1, 0)


def test_append_cost_by_growth_policy() -> None:
    assert copies_for_appends(100_000, factor=2) < 2 * 100_000
    sizes = [1_000, 2_000, 4_000, 8_000]
    fixed = [copies_for_appends(n, increment=10) for n in sizes]
    assert growth_exponent(sizes, fixed) == pytest.approx(2, abs=0.05)
    with pytest.raises(ValueError):
        copies_for_appends(10)


def test_measured_exponents_match_theory() -> None:
    sizes = [100, 200, 400]
    for solution, exponent in ((pair_brute_force, 2), (pair_two_pointers, 1), (pair_hash_set, 1)):
        operations = [solution(range(n), -1)[1] for n in sizes]
        assert growth_exponent(sizes, operations) == pytest.approx(exponent, abs=0.05)
        assert solution([1, 3, 5], 8)[0]
        assert not solution([4], 8)[0]
    assert best_time(lambda: None, repeats=2) >= 0
