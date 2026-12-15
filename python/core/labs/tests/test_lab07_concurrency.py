import asyncio
import sys
import threading
import time

import pytest

from pylabs import lab07_concurrency as lab


class TestThreads:
    def test_unsafe_counter_loses_updates_safe_counter_does_not(self):
        lost = 8 * 200 - lab.hammer(lab.UnsafeCounter())
        print(f"\nunsafe counter lost {lost} of 1600 increments")
        assert lost > 0
        assert lab.hammer(lab.SafeCounter()) == 1600

    def test_thread_pool_overlaps_io(self):
        def slow_fetch(url):
            time.sleep(0.2)
            if url == "bad":
                raise ConnectionError("refused")
            return url.upper()

        start = time.perf_counter()
        result = lab.fetch_all(["a", "b", "c", "d", "bad"], slow_fetch)
        elapsed = time.perf_counter() - start
        assert result["a"] == "A" and result["bad"] == "error: refused"
        assert elapsed < 0.6, f"5 x 0.2 s sleeps overlapped (took {elapsed:.2f} s)"

    def test_process_pool_computes_cpu_bound_work(self):
        assert lab.count_primes(100) == 25
        assert lab.count_primes_parallel([100, 1000]) == [25, 168]

    def test_bounded_queue_worker_processes_everything_in_order(self):
        seen = []
        w = lab.BoundedQueueWorker(seen.append, maxsize=2)
        for i in range(20):
            w.submit(i)
        w.close()
        assert seen == list(range(20))

    def test_threading_local_is_per_thread(self):
        local = threading.local()
        local.name = "main"
        seen = []
        t = threading.Thread(target=lambda: seen.append(getattr(local, "name", None)))
        t.start(); t.join()
        assert seen == [None] and local.name == "main"

    def test_gil_status_reported(self):
        enabled = getattr(sys, "_is_gil_enabled", lambda: True)()   # 3.13+; GIL builds return True
        assert isinstance(enabled, bool)


class TestAsyncio:
    def test_gather_limited_caps_concurrency_and_keeps_order(self):
        in_flight = peak = 0

        async def job(i):
            nonlocal in_flight, peak
            in_flight += 1
            peak = max(peak, in_flight)
            await asyncio.sleep(0.01)
            in_flight -= 1
            return i

        results = asyncio.run(lab.gather_limited([job(i) for i in range(20)], limit=3))
        assert results == list(range(20)) and peak == 3

    def test_task_group_success(self):
        async def get(part):
            await asyncio.sleep(0.01)
            return part.upper()
        assert asyncio.run(lab.fetch_dashboard(get, ["a", "b"], timeout=1)) == {"a": "A", "b": "B"}

    def test_task_group_failure_cancels_siblings(self):
        cancelled = []

        async def get(part):
            if part == "bad":
                await asyncio.sleep(0.01)
                raise ValueError("boom")
            try:
                await asyncio.sleep(10)
            except asyncio.CancelledError:
                cancelled.append(part)
                raise

        with pytest.raises(ExceptionGroup) as info:
            asyncio.run(lab.fetch_dashboard(get, ["slow", "bad"], timeout=5))
        assert info.group_contains(ValueError)
        assert cancelled == ["slow"]

    def test_timeout_cancels_everything(self):
        async def get(part):
            await asyncio.sleep(10)
        start = time.perf_counter()
        with pytest.raises(TimeoutError):
            asyncio.run(lab.fetch_dashboard(get, ["a", "b"], timeout=0.05))
        assert time.perf_counter() - start < 1

    def test_first_completed_cancels_losers(self):
        cancelled = []

        async def replica(name, delay):
            try:
                await asyncio.sleep(delay)
                return name
            except asyncio.CancelledError:
                cancelled.append(name)
                raise

        winner = asyncio.run(lab.first_completed([replica("slow", 1), replica("fast", 0.01)]))
        assert winner == "fast" and cancelled == ["slow"]

    def test_queue_pipeline(self):
        assert asyncio.run(lab.pipeline(list(range(10)))) == [n * n for n in range(10)]

    def test_blocking_call_in_thread_keeps_loop_responsive(self):
        ticks = []

        async def ticker():
            for _ in range(5):
                ticks.append(1)
                await asyncio.sleep(0.02)

        def blocking():
            time.sleep(0.15)
            return len(ticks)       # how many ticks happened while we were blocked

        async def main():
            return await asyncio.gather(lab.run_blocking(blocking), ticker())

        ticks_during_block, _ = asyncio.run(main())
        assert ticks_during_block >= 3, "the loop kept running while the thread blocked"

    def test_coroutine_does_nothing_until_awaited(self):
        ran = []

        async def f():
            ran.append(1)

        coro = f()
        assert ran == []
        coro.close()   # avoid "coroutine was never awaited" warning
