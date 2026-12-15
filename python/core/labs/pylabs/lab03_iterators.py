"""Lab 03 - Iterators, generators and lazy pipelines (docs Level 3, topics 21-30)."""
from __future__ import annotations

import itertools
import re
from collections import deque
from collections.abc import Generator, Iterable, Iterator


class Countdown:
    """An *iterable*: each iter() call returns a fresh iterator, so it can be looped over many times."""

    def __init__(self, start: int) -> None:
        self.start = start

    def __iter__(self) -> Iterator[int]:
        return CountdownIterator(self.start)


class CountdownIterator:
    """An *iterator*: single pass, __iter__ returns self, __next__ raises StopIteration when done."""

    def __init__(self, current: int) -> None:
        self.current = current

    def __iter__(self) -> CountdownIterator:
        return self

    def __next__(self) -> int:
        if self.current <= 0:
            raise StopIteration
        self.current -= 1
        return self.current + 1


def countdown(start: int) -> Iterator[int]:
    """The same as Countdown, as a generator function: the state machine is written for you."""
    while start > 0:
        yield start
        start -= 1


def chunked(iterable: Iterable, size: int) -> Iterator[tuple]:
    """Like itertools.batched (3.12+). Works on any iterable, including infinite ones."""
    if size < 1:
        raise ValueError("size must be >= 1")
    it = iter(iterable)
    while batch := tuple(itertools.islice(it, size)):
        yield batch


def sliding_window(iterable: Iterable, n: int) -> Iterator[tuple]:
    it = iter(iterable)
    window = deque(itertools.islice(it, n - 1), maxlen=n)
    for x in it:
        window.append(x)
        yield tuple(window)


def flatten(items) -> Iterator:
    """Recursively flatten nested lists/tuples; strings stay whole. `yield from` delegates to a sub-generator."""
    for item in items:
        if isinstance(item, (list, tuple)):
            yield from flatten(item)
        else:
            yield item


# --- generator pipeline: each stage pulls one item at a time, memory stays flat ----------
LOG_LINE = re.compile(r"(?P<level>[A-Z]+) (?P<service>\w+) (?P<ms>\d+)ms")


def grep(lines: Iterable[str], pattern: str) -> Iterator[str]:
    return (line for line in lines if pattern in line)


def parse(lines: Iterable[str]) -> Iterator[dict]:
    for line in lines:
        if m := LOG_LINE.search(line):
            yield {"level": m["level"], "service": m["service"], "ms": int(m["ms"])}


def slowest_by_service(lines: Iterable[str]) -> dict[str, int]:
    result: dict[str, int] = {}
    for rec in parse(grep(lines, "ERROR")):
        result[rec["service"]] = max(result.get(rec["service"], 0), rec["ms"])
    return result


# --- generators as coroutines: send(), return values, close() ------------------------
def running_average() -> Generator[float | None, float, int]:
    """send() numbers in, get the running average out; the return value is how many were averaged."""
    total = count = 0
    average = None
    while True:
        value = yield average
        if value is None:      # sentinel: stop and return the count through StopIteration.value
            return count
        total += value
        count += 1
        average = total / count


def delegating_averager(results: list[int]) -> Generator[float | None, float, None]:
    """yield from forwards send() to the sub-generator and captures its return value."""
    count = yield from running_average()
    results.append(count)


class Resource:
    def __init__(self) -> None:
        self.closed = False


def read_with_cleanup(resource: Resource, items: Iterable) -> Iterator:
    """finally runs when the generator is exhausted, closed, or garbage-collected mid-iteration."""
    try:
        yield from items
    finally:
        resource.closed = True


def unique_everseen(iterable: Iterable, key=None) -> Iterator:
    seen = set()
    for element in iterable:
        k = element if key is None else key(element)
        if k not in seen:
            seen.add(k)
            yield element


def group_runs(iterable: Iterable[str]) -> list[tuple[str, int]]:
    """Run-length encode with groupby. groupby groups *consecutive* equal keys only."""
    return [(k, sum(1 for _ in g)) for k, g in itertools.groupby(iterable)]


def primes() -> Iterator[int]:
    """Infinite generator (incremental sieve): consumers decide how many to take."""
    composites: dict[int, list[int]] = {}
    for n in itertools.count(2):
        if n not in composites:
            yield n
            composites[n * n] = [n]
        else:
            for p in composites.pop(n):
                composites.setdefault(n + p, []).append(p)
