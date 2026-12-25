from dataclasses import FrozenInstanceError
from decimal import Decimal

import pytest
from collections_idioms import group_by, layered_config, top_k
from decorators import retry
from fundamentals_solutions import flatten, ttl_cache
from generator_pipeline import chunked, parse_key_values, running_mean
from object_model import CsvExporter, Exporter, Money, PoolSettings


def test_collections_idioms() -> None:
    assert group_by(["a", "bb", "c"], len) == {1: ["a", "c"], 2: ["bb"]}
    assert top_k("aabbbc", 2) == [("b", 3), ("a", 2)]
    defaults = {"port": 80, "host": "x"}
    config = layered_config({"port": 8080}, defaults)
    config["host"] = "changed"
    assert config["port"] == 8080
    assert defaults == {"port": 80, "host": "x"}


def test_retry_backs_off_then_succeeds() -> None:
    delays: list[float] = []
    calls = 0

    @retry(attempts=3, base_delay=1, exceptions=(ConnectionError,), sleep=delays.append)
    def flaky() -> str:
        nonlocal calls
        calls += 1
        if calls < 3:
            raise ConnectionError
        return "ok"

    assert flaky() == "ok"
    assert len(delays) == 2 and 0 <= delays[0] <= 1 and 0 <= delays[1] <= 2


def test_retry_gives_up_and_ignores_other_errors() -> None:
    calls: list[int] = []

    @retry(attempts=2, exceptions=(ConnectionError,), sleep=lambda _: None)
    def fail(error: Exception) -> None:
        calls.append(1)
        raise error

    with pytest.raises(ConnectionError):
        fail(ConnectionError())
    assert len(calls) == 2
    with pytest.raises(KeyError):
        fail(KeyError())
    assert len(calls) == 3


def test_pipeline() -> None:
    assert list(chunked(range(5), 2)) == [[0, 1], [2, 3], [4]]
    assert list(chunked([], 2)) == []
    with pytest.raises(ValueError):
        list(chunked([1], 0))
    assert list(parse_key_values(["a=1 b=x=y", "", "junk"])) == [{"a": "1", "b": "x=y"}]
    mean = running_mean()
    next(mean)
    assert [mean.send(v) for v in (2, 4, 9)] == [2, 3, 5]


def test_object_model() -> None:
    five = Money(Decimal(5), "EUR")
    assert five + five == Money(Decimal(10), "EUR")
    assert len({five, Money(Decimal(5), "EUR")}) == 1
    with pytest.raises(ValueError):
        five + Money(Decimal(1), "USD")
    with pytest.raises(FrozenInstanceError):
        five.amount = Decimal(1)  # type: ignore[misc]
    settings = PoolSettings(size=5, timeout=1)
    with pytest.raises(ValueError, match="size"):
        settings.size = 0
    assert settings.size == 5
    assert Exporter.registry["csv"] is CsvExporter
    assert CsvExporter().export({"a": 1, "b": "x"}) == "1,x"


def test_flatten_handles_extreme_depth() -> None:
    assert list(flatten([1, [2, (3, [])], "ab"])) == [1, 2, 3, "ab"]
    deep: list[object] = [1]
    for _ in range(50_000):
        deep = [deep]
    assert list(flatten(deep)) == [1]
    while isinstance(deep[0], list):  # unwind iteratively
        deep = deep[0]


def test_ttl_cache_expires() -> None:
    now, calls = 0.0, 0

    @ttl_cache(ttl=10, clock=lambda: now)
    def load(key: str) -> int:
        nonlocal calls
        calls += 1
        return calls

    assert (load("a"), load("a")) == (1, 1)
    now = 10.0
    assert load("a") == 2
