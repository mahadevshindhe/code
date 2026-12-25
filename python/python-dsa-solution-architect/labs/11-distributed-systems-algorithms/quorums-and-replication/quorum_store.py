"""Leaderless replication with tunable quorums, in the style of Dynamo."""

from dataclasses import dataclass


class QuorumError(RuntimeError):
    """Too few replicas are reachable for the requested consistency."""


@dataclass(frozen=True, order=True)
class Versioned:
    version: int
    value: str


class QuorumStore:
    """N replicas, W write acknowledgements, R read replies.

    R + W > N makes every read set overlap the latest write set. Lower settings buy
    availability and latency at the price of stale reads. For illustration, writes go to the
    first W live replicas and reads ask the last R, which is the least favourable overlap.

    shortcut: one coordinator issues versions; with several, use vector clocks (level 11,
    clocks) to detect concurrent writes.
    """

    def __init__(self, n: int, r: int, w: int) -> None:
        if not (1 <= r <= n and 1 <= w <= n):
            raise ValueError("r and w must be between 1 and n")
        self.r, self.w = r, w
        self.replicas: list[dict[str, Versioned]] = [{} for _ in range(n)]
        self.down: set[int] = set()
        self._version = 0

    @property
    def strongly_consistent(self) -> bool:
        return self.r + self.w > len(self.replicas)

    def _live(self, needed: int) -> list[dict[str, Versioned]]:
        live = [data for i, data in enumerate(self.replicas) if i not in self.down]
        if len(live) < needed:
            raise QuorumError(f"need {needed} replicas, only {len(live)} reachable")
        return live

    def put(self, key: str, value: str) -> None:
        targets = self._live(self.w)[: self.w]
        self._version += 1
        for replica in targets:
            replica[key] = Versioned(self._version, value)

    def get(self, key: str) -> str | None:
        """Return the newest value among R replies, repairing the stale ones on the way."""
        contacted = self._live(self.r)[-self.r :]
        newest = max((data[key] for data in contacted if key in data), default=None)
        if newest is None:
            return None
        for replica in contacted:
            replica[key] = newest
        return newest.value

    def anti_entropy(self) -> None:
        """Background repair: bring every live replica up to the newest known versions."""
        live = self._live(1)
        for key in {key for data in live for key in data}:
            newest = max(data[key] for data in live if key in data)
            for replica in live:
                replica[key] = newest
