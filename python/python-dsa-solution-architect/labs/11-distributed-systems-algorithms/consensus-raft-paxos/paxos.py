"""Single-decree Paxos: agree on one value despite competing proposers and failures."""

from collections.abc import Sequence
from dataclasses import dataclass, field

Ballot = tuple[int, str]  # (round, proposer) is unique and totally ordered


@dataclass
class Acceptor:
    promised: Ballot = (0, "")
    accepted: tuple[Ballot, str] | None = None
    alive: bool = field(default=True, kw_only=True)

    def prepare(self, ballot: Ballot) -> tuple[bool, tuple[Ballot, str] | None]:
        """Phase 1: promise to ignore lower ballots, and reveal any value accepted so far."""
        if not self.alive or ballot <= self.promised:
            return False, None
        self.promised = ballot
        return True, self.accepted

    def accept(self, ballot: Ballot, value: str) -> bool:
        """Phase 2: accept unless a higher ballot has been promised."""
        if not self.alive or ballot < self.promised:
            return False
        self.promised, self.accepted = ballot, (ballot, value)
        return True


def prepare(acceptors: Sequence[Acceptor], ballot: Ballot, value: str) -> str | None:
    """Run phase 1; return the value that must be proposed, or None without a majority.

    Adopting the highest accepted value is the key safety rule: it may already be chosen.
    """
    replies = [accepted for ok, accepted in (a.prepare(ballot) for a in acceptors) if ok]
    if len(replies) <= len(acceptors) // 2:
        return None
    return max((r for r in replies if r is not None), default=(ballot, value))[1]


def accept(acceptors: Sequence[Acceptor], ballot: Ballot, value: str) -> bool:
    """Run phase 2; True means the value is chosen, permanently."""
    # a list, not a generator: every acceptor must receive the request
    return sum([a.accept(ballot, value) for a in acceptors]) > len(acceptors) // 2


def propose(acceptors: Sequence[Acceptor], ballot: Ballot, value: str) -> str | None:
    """Run both phases; return the chosen value (maybe another proposer's) or None."""
    adopted = prepare(acceptors, ballot, value)
    return adopted if adopted is not None and accept(acceptors, ballot, adopted) else None
