import pytest
from check_environment import problems
from growth_rates import estimated_seconds


def test_environment_problems_are_messages() -> None:
    assert all(isinstance(problem, str) for problem in problems())


def test_growth() -> None:
    assert estimated_seconds("O(n)", 10**7) == 1
    assert estimated_seconds("O(n^2)", 10**4) == 10
    with pytest.raises(ValueError):
        estimated_seconds("O(n)", 0)
