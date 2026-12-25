"""Raft consensus as a deterministic, tick-driven simulation.

Covers elections, log replication, commitment, crashes with recovery, and partitions. Time is
a tick counter and messages take one step, so every scenario is reproducible from its seed.

shortcut: "persistent" state lives in memory, and there are no snapshots, membership changes
or pre-vote. Use etcd or another proven implementation in production.
"""

import random
from collections.abc import Callable, Iterable
from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Generic, Protocol, TypeVar

HEARTBEAT_TICKS = 3
ELECTION_TICKS = (10, 20)


class StateMachine(Protocol):
    """Deterministic: replicas applying the same commands reach the same state."""

    def apply(self, command: Any) -> None: ...


M = TypeVar("M", bound=StateMachine)


class Role(Enum):
    FOLLOWER = "follower"
    CANDIDATE = "candidate"
    LEADER = "leader"


@dataclass(frozen=True)
class Entry:
    term: int
    command: Any  # None is the no-op a new leader appends


@dataclass(frozen=True)
class RequestVote:
    term: int
    last_index: int
    last_term: int


@dataclass(frozen=True)
class VoteReply:
    term: int
    granted: bool


@dataclass(frozen=True)
class AppendEntries:
    term: int
    previous_index: int
    previous_term: int
    entries: tuple[Entry, ...]
    commit_index: int


@dataclass(frozen=True)
class AppendReply:
    term: int
    success: bool
    match_index: int  # on failure: where the leader should retry from


Message = RequestVote | VoteReply | AppendEntries | AppendReply


@dataclass
class RaftNode(Generic[M]):
    name: str
    peers: list[str]
    rng: random.Random
    send: Callable[[str, str, Message], None]
    new_machine: Callable[[], M]

    # persistent: must reach stable storage before replying to any message
    term: int = 0
    voted_for: str | None = None
    log: list[Entry] = field(default_factory=lambda: [Entry(0, None)])  # index 0 is a sentinel

    def __post_init__(self) -> None:
        self.restart()

    def restart(self) -> None:
        """Lose volatile state, as a crash does; the state machine is rebuilt from the log."""
        self.commit_index = 0
        self.last_applied = 0
        self.machine = self.new_machine()
        self.votes: set[str] = set()
        self.next_index: dict[str, int] = {}
        self.match_index: dict[str, int] = {}
        self._become_follower(self.term)

    @property
    def majority(self) -> int:
        return (len(self.peers) + 1) // 2 + 1

    @property
    def last_index(self) -> int:
        return len(self.log) - 1

    def _reset_timer(self) -> None:
        self.elapsed = 0
        self.timeout = self.rng.randint(*ELECTION_TICKS)  # randomness makes split votes rare

    def _become_follower(self, term: int) -> None:
        if term > self.term:
            self.term, self.voted_for = term, None
        self.role = Role.FOLLOWER
        self._reset_timer()

    def tick(self) -> None:
        self.elapsed += 1
        if self.role is Role.LEADER:
            if self.elapsed >= HEARTBEAT_TICKS:
                self._replicate()
        elif self.elapsed >= self.timeout:
            self._start_election()

    def _start_election(self) -> None:
        self.role = Role.CANDIDATE
        self.term += 1
        self.voted_for = self.name
        self.votes = {self.name}
        self._reset_timer()
        for peer in self.peers:
            request = RequestVote(self.term, self.last_index, self.log[-1].term)
            self.send(self.name, peer, request)
        self._check_votes()

    def _check_votes(self) -> None:
        if len(self.votes) < self.majority:
            return
        self.role = Role.LEADER
        self.next_index = {peer: self.last_index + 1 for peer in self.peers}
        self.match_index = dict.fromkeys(self.peers, 0)
        # entries from older terms only become committable behind one from this term
        self.propose(None)

    def propose(self, command: Any) -> int:
        """Append to the leader's log and return the index. This does not mean committed."""
        if self.role is not Role.LEADER:
            raise RuntimeError(f"{self.name} is not the leader")
        self.log.append(Entry(self.term, command))
        self._replicate()
        self._advance_commit()
        return self.last_index

    def _replicate(self) -> None:
        self.elapsed = 0
        for peer in self.peers:
            self._send_entries(peer)

    def _send_entries(self, peer: str) -> None:
        previous = self.next_index[peer] - 1
        entries = tuple(self.log[previous + 1 :])
        self.send(
            self.name,
            peer,
            AppendEntries(self.term, previous, self.log[previous].term, entries, self.commit_index),
        )

    def receive(self, source: str, message: Message) -> None:
        if message.term > self.term:
            self._become_follower(message.term)
        match message:
            case RequestVote():
                self._on_request_vote(source, message)
            case VoteReply():
                if self.role is Role.CANDIDATE and message.term == self.term and message.granted:
                    self.votes.add(source)
                    self._check_votes()
            case AppendEntries():
                self._on_append(source, message)
            case AppendReply():
                if self.role is Role.LEADER and message.term == self.term:
                    self._on_append_reply(source, message)

    def _on_request_vote(self, source: str, request: RequestVote) -> None:
        # election restriction: never elect a node that might lack committed entries
        up_to_date = (request.last_term, request.last_index) >= (
            self.log[-1].term,
            self.last_index,
        )
        granted = request.term == self.term and self.voted_for in (None, source) and up_to_date
        if granted:
            self.voted_for = source
            self._reset_timer()
        self.send(self.name, source, VoteReply(self.term, granted))

    def _on_append(self, source: str, request: AppendEntries) -> None:
        if request.term < self.term:
            self.send(self.name, source, AppendReply(self.term, False, 0))
            return
        self._become_follower(request.term)
        previous = request.previous_index
        if previous > self.last_index or self.log[previous].term != request.previous_term:
            # everything committed is known to match, so back up at most to there
            retry_from = max(self.commit_index, min(previous - 1, self.last_index))
            self.send(self.name, source, AppendReply(self.term, False, retry_from))
            return
        for index, entry in enumerate(request.entries, start=previous + 1):
            # truncate only on a real conflict: a delayed message must not drop newer entries
            if index <= self.last_index and self.log[index].term != entry.term:
                del self.log[index:]
            if index > self.last_index:
                self.log.append(entry)
        match_index = previous + len(request.entries)
        self._commit_to(min(request.commit_index, match_index))
        self.send(self.name, source, AppendReply(self.term, True, match_index))

    def _on_append_reply(self, source: str, reply: AppendReply) -> None:
        if reply.success:
            self.match_index[source] = max(self.match_index[source], reply.match_index)
            self.next_index[source] = self.match_index[source] + 1
            self._advance_commit()
        else:
            # never back up past what the peer has already confirmed (stale rejections)
            self.next_index[source] = max(self.match_index[source], reply.match_index) + 1
            self._send_entries(source)

    def _advance_commit(self) -> None:
        replicated = sorted([self.last_index, *self.match_index.values()], reverse=True)
        candidate = replicated[self.majority - 1]
        # Raft section 5.4.2: count replicas only for entries of the current term
        if self.log[candidate].term == self.term:
            self._commit_to(candidate)

    def _commit_to(self, index: int) -> None:
        self.commit_index = max(self.commit_index, index)
        while self.last_applied < self.commit_index:
            self.last_applied += 1
            command = self.log[self.last_applied].command
            if command is not None:
                self.machine.apply(command)


class RaftCluster(Generic[M]):
    """Nodes plus a network that can lose nodes and split into groups."""

    def __init__(self, names: Iterable[str], new_machine: Callable[[], M], seed: int = 0) -> None:
        members = list(names)
        rng = random.Random(seed)
        self.nodes = {
            name: RaftNode(name, [n for n in members if n != name], rng, self._send, new_machine)
            for name in members
        }
        self.down: set[str] = set()
        self._groups: list[set[str]] = [set(members)]
        self._in_flight: list[tuple[str, str, Message]] = []

    def _send(self, source: str, target: str, message: Message) -> None:
        self._in_flight.append((source, target, message))

    def _connected(self, a: str, b: str) -> bool:
        return self.down.isdisjoint({a, b}) and any({a, b} <= group for group in self._groups)

    def step(self) -> None:
        """Deliver messages sent in the last step, then advance every live node one tick."""
        delivering, self._in_flight = self._in_flight, []
        for source, target, message in delivering:
            if self._connected(source, target):
                self.nodes[target].receive(source, message)
        for name, node in self.nodes.items():
            if name not in self.down:
                node.tick()

    def run(self, steps: int) -> None:
        for _ in range(steps):
            self.step()

    def leader(self) -> RaftNode[M] | None:
        """The live leader with the highest term; a cut-off old leader may exist beside it."""
        leaders = [
            node
            for name, node in self.nodes.items()
            if name not in self.down and node.role is Role.LEADER
        ]
        return max(leaders, key=lambda node: node.term, default=None)

    def elect(self, max_steps: int = 500) -> RaftNode[M]:
        """Run until some node leads; raise TimeoutError if none can."""
        for _ in range(max_steps):
            if leader := self.leader():
                return leader
            self.step()
        raise TimeoutError("no leader: a majority is unavailable")

    def execute(self, command: Any, max_steps: int = 200) -> RaftNode[M]:
        """Commit a command and return the leader that applied it.

        TimeoutError means the outcome is unknown: the command may still commit later. Clients
        therefore need idempotent commands or request ids before retrying.
        """
        leader = self.elect()
        index, term = leader.propose(command), leader.term
        for _ in range(max_steps):
            if leader.commit_index >= index and leader.log[index].term == term:
                return leader
            if leader.role is not Role.LEADER or leader.term != term:
                break
            self.step()
        raise TimeoutError("commit not confirmed; outcome unknown")

    def crash(self, name: str) -> None:
        self.nodes[name]  # unknown names raise KeyError
        self.down.add(name)

    def recover(self, name: str) -> None:
        self.down.remove(name)
        self.nodes[name].restart()

    def partition(self, *groups: Iterable[str]) -> None:
        """Allow traffic only inside each group; nodes left out are isolated."""
        self._groups = [set(group) for group in groups]

    def heal(self) -> None:
        self._groups = [set(self.nodes)]
