"""Per-client rate limiting with three classic algorithms.

shortcut: state is per process and idle clients are never evicted. Across instances, keep the
state in a shared store with atomic updates (a Redis Lua script) and a TTL per key.
"""

import time
from abc import ABC, abstractmethod
from collections import deque
from collections.abc import Callable
from dataclasses import dataclass
from threading import Lock


@dataclass(frozen=True)
class Decision:
    allowed: bool
    retry_after: float = 0.0  # seconds; maps to the HTTP 429 Retry-After header


class RateLimiter(ABC):
    """Thread-safe template; subclasses decide for one client at a given time."""

    def __init__(self, limit: int, window: float, clock: Callable[[], float] = time.monotonic):
        if limit < 1 or window <= 0:
            raise ValueError("limit must be at least 1 and window positive")
        self.limit = limit
        self.window = window
        self._clock = clock
        self._lock = Lock()

    def allow(self, client: str) -> Decision:
        with self._lock:
            return self._decide(client, self._clock())

    @abstractmethod
    def _decide(self, client: str, now: float) -> Decision: ...


class TokenBucket(RateLimiter):
    """Bursts up to ``limit``, then a steady ``limit / window`` rate. O(1) time and space."""

    def __init__(self, limit: int, window: float, clock: Callable[[], float] = time.monotonic):
        super().__init__(limit, window, clock)
        self._buckets: dict[str, tuple[float, float]] = {}  # client -> (tokens, updated at)

    def _decide(self, client: str, now: float) -> Decision:
        rate = self.limit / self.window
        tokens, updated = self._buckets.get(client, (float(self.limit), now))
        tokens = min(self.limit, tokens + (now - updated) * rate)
        allowed = tokens >= 1
        self._buckets[client] = (tokens - allowed, now)
        return Decision(True) if allowed else Decision(False, (1 - tokens) / rate)


class SlidingWindowLog(RateLimiter):
    """Exact: never more than ``limit`` in any window. O(limit) space per client."""

    def __init__(self, limit: int, window: float, clock: Callable[[], float] = time.monotonic):
        super().__init__(limit, window, clock)
        self._accepted: dict[str, deque[float]] = {}

    def _decide(self, client: str, now: float) -> Decision:
        accepted = self._accepted.setdefault(client, deque())
        while accepted and accepted[0] <= now - self.window:
            accepted.popleft()
        if len(accepted) >= self.limit:
            return Decision(False, accepted[0] + self.window - now)
        accepted.append(now)
        return Decision(True)


class SlidingWindowCounter(RateLimiter):
    """Approximates the log with two counters, assuming the last window was evenly spread. O(1)."""

    def __init__(self, limit: int, window: float, clock: Callable[[], float] = time.monotonic):
        super().__init__(limit, window, clock)
        self._counts: dict[str, tuple[int, int, int]] = {}  # window number, previous, current

    def _decide(self, client: str, now: float) -> Decision:
        number, offset = divmod(now, self.window)
        seen, previous, current = self._counts.get(client, (int(number), 0, 0))
        if number == seen + 1:
            previous, current = current, 0
        elif number > seen + 1:
            previous = current = 0
        allowed = previous * (1 - offset / self.window) + current + 1 <= self.limit
        self._counts[client] = (int(number), previous, current + allowed)
        # conservative: capacity always frees up by the next window
        return Decision(True) if allowed else Decision(False, self.window - offset)
