"""Lab 07 - Concurrency: threads, processes, asyncio (docs Level 7, topics 63-74)."""
from __future__ import annotations

import asyncio
import threading
import time
from collections.abc import Awaitable, Callable, Iterable
from concurrent.futures import ProcessPoolExecutor, ThreadPoolExecutor, as_completed


# --- threads ---------------------------------------------------------------
class UnsafeCounter:
    def __init__(self) -> None:
        self.value = 0

    def increment(self) -> None:
        current = self.value      # read ...
        time.sleep(0)             # ... give up the GIL, as a real preemption point would ...
        self.value = current + 1  # ... write: another thread's increment is lost


class SafeCounter:
    def __init__(self) -> None:
        self.value = 0
        self._lock = threading.Lock()

    def increment(self) -> None:
        with self._lock:
            current = self.value
            time.sleep(0)
            self.value = current + 1


def hammer(counter, threads: int = 8, per_thread: int = 200) -> int:
    def work():
        for _ in range(per_thread):
            counter.increment()
    ts = [threading.Thread(target=work) for _ in range(threads)]
    for t in ts:
        t.start()
    for t in ts:
        t.join()
    return counter.value


def fetch_all(urls: Iterable[str], fetch: Callable[[str], str], max_workers: int = 8) -> dict[str, str]:
    """I/O-bound fan-out on threads: the GIL is released while waiting on I/O."""
    with ThreadPoolExecutor(max_workers=max_workers, thread_name_prefix="fetch") as pool:
        futures = {pool.submit(fetch, u): u for u in urls}
        results = {}
        for fut in as_completed(futures):
            url = futures[fut]
            try:
                results[url] = fut.result()
            except Exception as e:   # one bad URL shouldn't sink the batch
                results[url] = f"error: {e}"
        return results


def count_primes(limit: int) -> int:
    """CPU-bound and pure Python: threads won't speed this up on a GIL build, processes will."""
    sieve = bytearray([1]) * (limit + 1)
    sieve[:2] = b"\x00\x00"
    for i in range(2, int(limit ** 0.5) + 1):
        if sieve[i]:
            sieve[i * i::i] = bytearray(len(sieve[i * i::i]))
    return sum(sieve)


def count_primes_parallel(limits: list[int], workers: int = 2) -> list[int]:
    # functions sent to processes must be importable (top level): pickle sends them by name
    with ProcessPoolExecutor(max_workers=workers) as pool:
        return list(pool.map(count_primes, limits))


class BoundedQueueWorker:
    """Producer/consumer on threads with a bounded queue (back-pressure) and a sentinel to stop."""

    _STOP = object()

    def __init__(self, handler: Callable[[object], None], maxsize: int = 10) -> None:
        import queue
        self._q: queue.Queue = queue.Queue(maxsize=maxsize)
        self._handler = handler
        self._thread = threading.Thread(target=self._run, daemon=True)
        self._thread.start()

    def submit(self, item: object, timeout: float | None = None) -> None:
        self._q.put(item, timeout=timeout)   # blocks when full: the producer slows down

    def _run(self) -> None:
        while (item := self._q.get()) is not self._STOP:
            try:
                self._handler(item)
            finally:
                self._q.task_done()
        self._q.task_done()

    def close(self) -> None:
        self._q.put(self._STOP)
        self._thread.join()


# --- asyncio ---------------------------------------------------------------
async def gather_limited[T](coros: Iterable[Awaitable[T]], limit: int) -> list[T]:
    """Run awaitables concurrently with at most `limit` in flight; results keep input order."""
    sem = asyncio.Semaphore(limit)

    async def guarded(c: Awaitable[T]) -> T:
        async with sem:
            return await c

    return await asyncio.gather(*(guarded(c) for c in coros))


async def fetch_dashboard(get: Callable[[str], Awaitable[str]], parts: list[str],
                          timeout: float) -> dict[str, str]:
    """Structured concurrency: TaskGroup cancels siblings when one fails; timeout bounds the whole."""
    async with asyncio.timeout(timeout):
        async with asyncio.TaskGroup() as tg:
            tasks = {p: tg.create_task(get(p)) for p in parts}
    return {p: t.result() for p, t in tasks.items()}


async def first_completed[T](coros: list[Awaitable[T]]) -> T:
    """Hedged request: take the fastest, cancel the rest."""
    tasks = [asyncio.ensure_future(c) for c in coros]
    try:
        done, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
        return done.pop().result()
    finally:
        for t in tasks:
            t.cancel()
        await asyncio.gather(*tasks, return_exceptions=True)   # let cancellations finish


async def pipeline(items: list[int], workers: int = 3) -> list[int]:
    """asyncio.Queue producer/consumers; join() waits for every item to be processed."""
    q: asyncio.Queue[int] = asyncio.Queue(maxsize=5)
    out: list[int] = []

    async def worker() -> None:
        while True:
            n = await q.get()
            try:
                await asyncio.sleep(0)
                out.append(n * n)
            finally:
                q.task_done()

    consumers = [asyncio.create_task(worker()) for _ in range(workers)]
    for n in items:
        await q.put(n)
    await q.join()
    for c in consumers:
        c.cancel()
    await asyncio.gather(*consumers, return_exceptions=True)
    return sorted(out)


async def run_blocking(func: Callable[[], object]) -> object:
    """Never call blocking code directly in a coroutine: it freezes the whole event loop."""
    return await asyncio.to_thread(func)
