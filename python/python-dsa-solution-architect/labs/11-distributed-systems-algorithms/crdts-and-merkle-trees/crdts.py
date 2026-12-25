"""State-based CRDTs: replicas accept writes independently and always converge.

Every ``merge`` is commutative, associative and idempotent, so messages may be reordered,
duplicated or batched freely. The price is metadata growth and no global invariants
(a counter cannot enforce "never below zero").
"""

from dataclasses import dataclass, field
from uuid import uuid4


@dataclass
class PNCounter:
    """Counter supporting decrements; each replica only writes its own slots."""

    replica: str
    increments: dict[str, int] = field(default_factory=dict)
    decrements: dict[str, int] = field(default_factory=dict)

    @property
    def value(self) -> int:
        return sum(self.increments.values()) - sum(self.decrements.values())

    def add(self, amount: int) -> None:
        slots = self.increments if amount >= 0 else self.decrements
        slots[self.replica] = slots.get(self.replica, 0) + abs(amount)

    def merge(self, other: "PNCounter") -> None:
        for mine, theirs in (
            (self.increments, other.increments),
            (self.decrements, other.decrements),
        ):
            for replica, count in theirs.items():
                mine[replica] = max(mine.get(replica, 0), count)


@dataclass
class LWWRegister:
    """Last writer wins; the replica name breaks ties. Concurrent updates are lost silently."""

    replica: str
    value: str | None = None
    stamp: tuple[int, str] = (0, "")

    def set(self, value: str, timestamp: int) -> None:
        self._apply(value, (timestamp, self.replica))

    def merge(self, other: "LWWRegister") -> None:
        self._apply(other.value, other.stamp)

    def _apply(self, value: str | None, stamp: tuple[int, str]) -> None:
        if stamp > self.stamp:
            self.value, self.stamp = value, stamp


@dataclass
class ORSet:
    """Observed-remove set: an add concurrent with a remove survives.

    shortcut: tombstones are kept forever; collect them once every replica has seen them.
    """

    _added: dict[str, set[str]] = field(default_factory=dict)
    _removed: set[str] = field(default_factory=set)

    def add(self, item: str) -> None:
        self._added.setdefault(item, set()).add(uuid4().hex)

    def remove(self, item: str) -> None:
        """Remove only the add-tags seen so far on this replica."""
        self._removed |= self._added.get(item, set())

    def __contains__(self, item: str) -> bool:
        return bool(self._added.get(item, set()) - self._removed)

    def items(self) -> set[str]:
        return {item for item in self._added if item in self}

    def merge(self, other: "ORSet") -> None:
        for item, tags in other._added.items():
            self._added.setdefault(item, set()).update(tags)
        self._removed |= other._removed
