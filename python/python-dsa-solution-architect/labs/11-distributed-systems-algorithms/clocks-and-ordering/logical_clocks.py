"""Ordering events without trusting wall clocks."""

import time
from collections.abc import Callable, Mapping
from dataclasses import dataclass, field
from enum import Enum


@dataclass
class LamportClock:
    """If a happened before b then L(a) < L(b). The converse does not hold."""

    time: int = 0

    def tick(self) -> int:
        """Advance for a local event or a send."""
        self.time += 1
        return self.time

    def receive(self, remote: int) -> int:
        self.time = max(self.time, remote)
        return self.tick()


class Order(Enum):
    BEFORE = "before"
    AFTER = "after"
    EQUAL = "equal"
    CONCURRENT = "concurrent"


def compare(a: Mapping[str, int], b: Mapping[str, int]) -> Order:
    """Compare vector timestamps. CONCURRENT means a real conflict to resolve."""
    nodes = a.keys() | b.keys()
    a_behind = any(a.get(n, 0) < b.get(n, 0) for n in nodes)
    b_behind = any(b.get(n, 0) < a.get(n, 0) for n in nodes)
    if a_behind and b_behind:
        return Order.CONCURRENT
    if a_behind:
        return Order.BEFORE
    return Order.AFTER if b_behind else Order.EQUAL


@dataclass
class VectorClock:
    """Captures causality exactly, at O(nodes) metadata per message."""

    node: str
    counts: dict[str, int] = field(default_factory=dict)

    def tick(self) -> dict[str, int]:
        self.counts[self.node] = self.counts.get(self.node, 0) + 1
        return dict(self.counts)

    def receive(self, remote: Mapping[str, int]) -> dict[str, int]:
        for node, count in remote.items():
            self.counts[node] = max(self.counts.get(node, 0), count)
        return self.tick()


@dataclass(frozen=True, order=True)
class Timestamp:
    wall: int
    logical: int


class HybridLogicalClock:
    """Causal like Lamport, yet close to physical time (CockroachDB, YugabyteDB).

    shortcut: accepts any remote time; production clocks reject excessive skew.
    """

    def __init__(self, now: Callable[[], int] = time.time_ns) -> None:
        self._now = now
        self._last = Timestamp(0, 0)

    def tick(self) -> Timestamp:
        return self.receive(self._last)

    def receive(self, remote: Timestamp) -> Timestamp:
        wall = self._now()
        latest = max(self._last, remote)
        # if physical time has not moved past what we have seen, order with the logical part
        self._last = (
            Timestamp(wall, 0) if wall > latest.wall else Timestamp(latest.wall, latest.logical + 1)
        )
        return self._last
