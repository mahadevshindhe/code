"""Asyncio patterns for services that call other services."""

import asyncio
from collections.abc import Awaitable, Callable, Iterable
from enum import Enum
from typing import TypeVar

T = TypeVar("T")
R = TypeVar("R")


async def bounded_map(func: Callable[[T], Awaitable[R]], items: Iterable[T], limit: int) -> list[R]:
    """Run ``func`` over items with at most ``limit`` in flight; results keep input order.

    A failure cancels the rest and surfaces as an ExceptionGroup. A fixed set of workers
    pulls items, so a huge input does not create a huge number of tasks.
    """
    if limit < 1:
        raise ValueError("limit must be at least 1")
    pending = iter(enumerate(items))
    results: dict[int, R] = {}

    async def worker() -> None:
        for i, item in pending:
            results[i] = await func(item)

    async with asyncio.TaskGroup() as group:
        for _ in range(limit):
            group.create_task(worker())
    return [results[i] for i in range(len(results))]


class CircuitOpenError(RuntimeError):
    """The dependency is failing, so the call was rejected without being attempted."""


class State(Enum):
    CLOSED = "closed"
    OPEN = "open"
    HALF_OPEN = "half-open"


class CircuitBreaker:
    """Fail fast after ``threshold`` consecutive failures; test recovery after ``cooldown``.

    Protects the caller's own resources, and gives the dependency room to recover.
    """

    def __init__(self, threshold: int, cooldown: float, clock: Callable[[], float]) -> None:
        self._threshold = threshold
        self._cooldown = cooldown
        self._clock = clock
        self._failures = 0
        self._opened_at = 0.0
        self.state = State.CLOSED

    async def call(self, func: Callable[[], Awaitable[R]]) -> R:
        if self.state is State.OPEN and self._clock() - self._opened_at >= self._cooldown:
            self.state = State.HALF_OPEN  # this caller becomes the single probe
        elif self.state is not State.CLOSED:
            raise CircuitOpenError
        try:
            result = await func()
        except BaseException as error:
            # a cancelled probe proves nothing, but must not leave the breaker half-open
            if isinstance(error, Exception) or self.state is State.HALF_OPEN:
                self._record_failure()
            raise
        self._failures = 0
        self.state = State.CLOSED
        return result

    def _record_failure(self) -> None:
        self._failures += 1
        if self.state is State.HALF_OPEN or self._failures >= self._threshold:
            self.state = State.OPEN
            self._opened_at = self._clock()
