import asyncio
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import pytest
from async_patterns import CircuitBreaker, CircuitOpenError, State, bounded_map
from bench_harness import benchmark, compare
from executor_choice import cpu_bound, elapsed, io_bound
from memory_layouts import bytes_per_point
from performance_solutions import amdahl_speedup, hedged, percentile
from profile_tools import fast_unique, profile, profile_to, slow_unique


def test_benchmark_ranks_candidates(capsys: pytest.CaptureFixture[str]) -> None:
    values = list(range(20_000))
    results = compare({"slow": lambda: sum(values), "fast": lambda: values[0]})
    assert [result.name for result in results] == ["fast", "slow"]
    assert "median" in capsys.readouterr().out
    result = benchmark("noop", lambda: None, repeats=2, min_seconds=0.001)
    assert 0 < result.best <= result.median


def test_profiling(tmp_path: Path) -> None:
    data = [3, 1, 3, 2]
    result, report = profile(lambda: slow_unique(data))
    assert result == [3, 1, 2] == fast_unique(data)
    assert "slow_unique" in report
    with profile_to(str(tmp_path / "out.prof")):
        fast_unique(data)
    assert (tmp_path / "out.prof").stat().st_size > 0


def test_memory_layouts() -> None:
    size = bytes_per_point(2_000)
    assert size["array"] < size["slots"] < min(size["tuple"], size["dataclass"], size["dict"])
    assert size["array"] == pytest.approx(16, rel=0.2)


def test_threads_overlap_io() -> None:
    assert cpu_bound(4) == 14
    assert elapsed(ThreadPoolExecutor(4), io_bound, 0.1) < 0.3  # 0.4 s when serial


def test_bounded_map_limits_concurrency_and_keeps_order() -> None:
    active = peak = 0

    async def work(n: int) -> int:
        nonlocal active, peak
        active += 1
        peak = max(peak, active)
        await asyncio.sleep(0.001 * (5 - n % 5))
        active -= 1
        return n * n

    assert asyncio.run(bounded_map(work, range(20), limit=4)) == [n * n for n in range(20)]
    assert peak == 4
    assert asyncio.run(bounded_map(work, [], limit=4)) == []


def test_bounded_map_propagates_failure() -> None:
    async def fail(_: int) -> None:
        raise ConnectionError

    with pytest.raises(ExceptionGroup) as caught:
        asyncio.run(bounded_map(fail, [1, 2], limit=1))
    assert caught.group_contains(ConnectionError)


def test_circuit_breaker() -> None:
    now = 0.0

    async def good() -> str:
        return "ok"

    async def bad() -> str:
        raise ConnectionError

    async def scenario() -> None:
        nonlocal now
        breaker = CircuitBreaker(threshold=2, cooldown=10, clock=lambda: now)
        for _ in range(2):
            with pytest.raises(ConnectionError):
                await breaker.call(bad)
        with pytest.raises(CircuitOpenError):
            await breaker.call(good)
        now = 10.0
        with pytest.raises(ConnectionError):
            await breaker.call(bad)  # the failed probe opens it again
        with pytest.raises(CircuitOpenError):
            await breaker.call(good)
        now = 20.0
        started = asyncio.Event()

        async def hang() -> str:
            started.set()
            await asyncio.sleep(60)
            return "never"

        probe = asyncio.create_task(breaker.call(hang))
        await started.wait()
        with pytest.raises(CircuitOpenError):
            await breaker.call(good)  # only one probe at a time
        probe.cancel()
        with pytest.raises(asyncio.CancelledError):
            await probe
        now = 30.0
        assert await breaker.call(good) == "ok"  # a cancelled probe did not wedge it
        assert breaker.state is State.CLOSED

    asyncio.run(scenario())


def test_hedged_requests() -> None:
    calls = 0

    async def first_is_slow() -> int:
        nonlocal calls
        calls += 1
        me = calls
        await asyncio.sleep(5 if me == 1 else 0)
        return me

    assert asyncio.run(hedged(first_is_slow, delay=0.01)) == 2
    calls = 1
    assert asyncio.run(hedged(first_is_slow, delay=1)) == 2
    assert calls == 2  # fast enough, so no second request

    async def fail() -> int:
        raise ConnectionError

    with pytest.raises(ConnectionError):
        asyncio.run(hedged(fail, delay=0.01))


def test_exercises() -> None:
    samples = list(range(1, 101))
    assert (percentile(samples, 50), percentile(samples, 99), percentile([7], 1)) == (50, 99, 7)
    with pytest.raises(ValueError):
        percentile([], 50)
    assert amdahl_speedup(0.95, 10**9) == pytest.approx(20)
    assert amdahl_speedup(0.5, 1) == 1
