"""Epidemic dissemination and adaptive failure detection."""

import math
import random
from collections import deque


def gossip_rounds(nodes: int, fanout: int, rng: random.Random, loss: float = 0.0) -> int:
    """Rounds until a rumor from one node reaches all, each informed node pushing to ``fanout``.

    Grows as O(log n) and shrugs off message loss, with no coordinator.
    """
    if nodes < 1 or fanout < 1 or not 0 <= loss < 1:
        raise ValueError("need nodes >= 1, fanout >= 1 and 0 <= loss < 1")
    informed = {0}
    rounds = 0
    while len(informed) < nodes:
        rounds += 1
        for _ in range(len(informed) * fanout):
            if rng.random() >= loss:
                informed.add(rng.randrange(nodes))
    return rounds


class PhiAccrualDetector:
    """Suspicion as a continuous score rather than a fixed timeout (Akka, Cassandra).

    phi = -log10(P(a heartbeat still arrives after this long)), so phi 8 means roughly a one in
    10^8 chance of being wrong. It adapts to each link's usual delay and jitter.
    """

    def __init__(self, window: int = 100, min_deviation: float = 0.05) -> None:
        self._intervals: deque[float] = deque(maxlen=window)
        self._min_deviation = min_deviation
        self._last: float | None = None

    def heartbeat(self, now: float) -> None:
        if self._last is not None:
            self._intervals.append(now - self._last)
        self._last = now

    def phi(self, now: float) -> float:
        """Return the suspicion level; 0 until there is enough history."""
        if self._last is None or not self._intervals:
            return 0.0
        mean = sum(self._intervals) / len(self._intervals)
        variance = sum((i - mean) ** 2 for i in self._intervals) / len(self._intervals)
        deviation = max(math.sqrt(variance), self._min_deviation)
        overdue = (now - self._last - mean) / deviation
        probability = math.erfc(overdue / math.sqrt(2)) / 2
        return -math.log10(probability) if probability > 0 else math.inf
