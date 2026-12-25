"""Leader election without a full consensus log, and how to stay safe with it."""

from collections.abc import Callable, Collection
from dataclasses import dataclass


def bully_election(alive: Collection[int], initiator: int) -> tuple[int, int]:
    """Highest live id wins. Returns ``(leader, messages sent)``; O(n^2) messages worst case.

    Assumes reliable failure detection. Under a partition each side elects its own leader, so
    never guard data with this alone.
    """
    if initiator not in alive:
        raise ValueError("initiator must be alive")
    messages = 0
    pending, started = [initiator], {initiator}
    while pending:
        node = pending.pop()
        higher = {other for other in alive if other > node}
        messages += 2 * len(higher)  # ELECTION plus the OK reply
        pending += higher - started
        started |= higher
    return max(alive), messages + len(alive) - 1  # the winner announces itself


@dataclass(frozen=True)
class Lease:
    holder: str
    token: int
    expires_at: float


class LeaseManager:
    """Time-limited leadership with fencing tokens.

    A paused leader (long GC, VM migration) can wake up believing it still leads. The lease
    cannot prevent that; the increasing token lets storage reject its writes.

    shortcut: a single in-memory authority; back it with etcd, ZooKeeper or a database row.
    """

    def __init__(self, duration: float, clock: Callable[[], float]) -> None:
        self._duration = duration
        self._clock = clock
        self._token = 0
        self._lease: Lease | None = None

    def acquire(self, holder: str) -> Lease | None:
        """Take a free or expired lease, or renew your own; None if someone else holds it."""
        now = self._clock()
        current = self._lease if self._lease and now < self._lease.expires_at else None
        if current and current.holder != holder:
            return None
        if current is None:
            self._token += 1
        self._lease = Lease(holder, self._token, now + self._duration)
        return self._lease


class FencedStore:
    """Storage that refuses writes carrying a token older than one it has seen."""

    def __init__(self) -> None:
        self._highest_token = 0
        self.data: dict[str, str] = {}

    def write(self, key: str, value: str, token: int) -> bool:
        if token < self._highest_token:
            return False
        self._highest_token = token
        self.data[key] = value
        return True
