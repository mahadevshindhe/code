import math
import random
from collections import Counter
from itertools import permutations
from typing import Any

import pytest
from crdts import LWWRegister, ORSet, PNCounter
from distributed_solutions import keys_to_sync, quorum_availability, resolve_siblings
from gossip import PhiAccrualDetector, gossip_rounds
from hash_ring import HashRing
from leader_election import FencedStore, LeaseManager, bully_election
from logical_clocks import HybridLogicalClock, LamportClock, Order, VectorClock, compare
from merkle_tree import MerkleTree, differing_leaves, verify
from paxos import Acceptor, accept, prepare, propose
from placement import assign_bounded, jump_hash, rendezvous_nodes
from quorum_store import QuorumError, QuorumStore
from raft import RaftCluster, Role


def test_logical_clocks() -> None:
    lamport = LamportClock()
    lamport.tick()
    assert lamport.receive(10) == 11
    a, b = VectorClock("a"), VectorClock("b")
    first = a.tick()
    independent = b.tick()
    assert compare(first, independent) is Order.CONCURRENT
    later = b.receive(first)
    assert compare(first, later) is Order.BEFORE
    assert compare(later, first) is Order.AFTER
    assert compare(first, {**first, "z": 0}) is Order.EQUAL


def test_hybrid_clock_is_monotonic_when_wall_clock_goes_back() -> None:
    walls = iter([100, 90, 90, 200])
    clock = HybridLogicalClock(lambda: next(walls))
    stamps = [clock.tick() for _ in range(4)]
    assert stamps == sorted(set(stamps))
    assert (stamps[-1].wall, stamps[-1].logical) == (200, 0)


class Recorder:
    def __init__(self) -> None:
        self.applied: list[Any] = []

    def apply(self, command: Any) -> None:
        self.applied.append(command)


def cluster(size: int = 5, seed: int = 0) -> RaftCluster[Recorder]:
    return RaftCluster([f"n{i}" for i in range(size)], Recorder, seed)


def test_raft_replicates_to_all() -> None:
    raft = cluster()
    for i in range(5):
        raft.execute(i)
    raft.run(20)
    assert all(node.machine.applied == [0, 1, 2, 3, 4] for node in raft.nodes.values())
    single = cluster(size=1)
    assert single.execute("x").machine.applied == ["x"]


def test_raft_survives_leader_crash_and_recovery() -> None:
    raft = cluster()
    old = raft.execute("before").name
    raft.crash(old)
    assert raft.execute("after").name != old
    raft.recover(old)
    raft.run(60)
    assert raft.nodes[old].machine.applied == ["before", "after"]


def test_raft_minority_leader_cannot_commit() -> None:
    raft = cluster()
    old = raft.execute("a")
    others = [name for name in raft.nodes if name != old.name]
    raft.partition([old.name, others[0]], others[1:])
    old.propose("lost")
    raft.run(100)
    assert "lost" not in old.machine.applied
    assert raft.execute("b").name in others[1:]
    raft.heal()
    raft.run(100)
    assert all(node.machine.applied == ["a", "b"] for node in raft.nodes.values())


def test_raft_without_majority_times_out() -> None:
    raft = cluster(size=3)
    leader = raft.execute("a").name
    for name in [n for n in raft.nodes if n != leader]:
        raft.crash(name)
    with pytest.raises(TimeoutError):
        raft.execute("b")


@pytest.mark.parametrize("seed", range(25))
def test_raft_safety_under_random_faults(seed: int) -> None:
    """At most one leader per term, no divergence, and confirmed commands are never lost."""
    rng = random.Random(seed)
    raft = cluster(seed=seed)
    leaders: dict[int, str] = {}
    confirmed: list[int] = []
    for command in range(40):
        fault = rng.random()
        if fault < 0.15 and len(raft.down) < 2:
            raft.crash(rng.choice([n for n in raft.nodes if n not in raft.down]))
        elif fault < 0.3 and raft.down:
            raft.recover(rng.choice(sorted(raft.down)))
        elif fault < 0.45:
            names = rng.sample(sorted(raft.nodes), 5)
            cut = rng.randint(1, 4)
            raft.partition(names[:cut], names[cut:])
        elif fault < 0.65:
            raft.heal()
        try:
            raft.execute(command, max_steps=30)
            confirmed.append(command)
        except TimeoutError:
            pass
        for _ in range(rng.randrange(30)):
            raft.step()
            for node in raft.nodes.values():
                if node.role is Role.LEADER and node.name not in raft.down:
                    assert leaders.setdefault(node.term, node.name) == node.name
        histories = [node.machine.applied for node in raft.nodes.values()]
        longest = max(histories, key=len)
        assert all(history == longest[: len(history)] for history in histories)
    raft.heal()
    for name in sorted(raft.down):
        raft.recover(name)
    raft.run(100)  # a rejoining node with a higher term may first force a new election
    raft.execute("final")
    raft.run(100)
    histories = [node.machine.applied for node in raft.nodes.values()]
    assert all(history == histories[0] for history in histories)
    assert [c for c in histories[0] if c in confirmed] == confirmed
    assert len(confirmed) > 5


def test_paxos_keeps_the_chosen_value() -> None:
    acceptors = [Acceptor() for _ in range(5)]
    acceptors[0].alive = acceptors[1].alive = False
    assert propose(acceptors, (1, "p1"), "red") == "red"
    acceptors[0].alive = acceptors[1].alive = True
    acceptors[4].alive = False
    assert propose(acceptors, (2, "p2"), "blue") == "red"
    assert propose(acceptors, (1, "p9"), "green") is None  # stale ballot
    for acceptor in acceptors[:3]:
        acceptor.alive = False
    assert propose(acceptors, (3, "p1"), "x") is None  # no majority


def test_paxos_interleaved_proposers() -> None:
    acceptors = [Acceptor() for _ in range(3)]
    assert prepare(acceptors, (1, "a"), "red") == "red"
    assert prepare(acceptors, (2, "b"), "blue") == "blue"
    assert not accept(acceptors, (1, "a"), "red")  # pre-empted by the higher promise
    assert accept(acceptors, (2, "b"), "blue")


def test_leader_election_and_fencing() -> None:
    leader, few = bully_election({1, 2, 5}, initiator=5)
    assert leader == 5
    assert bully_election({1, 2, 5}, initiator=1)[1] > few
    with pytest.raises(ValueError):
        bully_election({1}, initiator=9)

    now = 0.0
    leases, store = LeaseManager(10, lambda: now), FencedStore()
    first = leases.acquire("a")
    assert first is not None and leases.acquire("b") is None
    now = 5.0
    renewed = leases.acquire("a")
    assert renewed is not None and renewed.token == first.token and renewed.expires_at == 15
    now = 15.0
    second = leases.acquire("b")
    assert second is not None and second.token > first.token
    assert store.write("k", "new", second.token)
    assert not store.write("k", "stale", first.token)  # the paused leader wakes up
    assert store.data == {"k": "new"}


def test_placement() -> None:
    nodes = ["a", "b", "c", "d"]
    keys = [str(i) for i in range(4_000)]
    before = {k: rendezvous_nodes(k, nodes)[0] for k in keys}
    assert all(800 < c < 1_200 for c in Counter(before.values()).values())
    after = {k: rendezvous_nodes(k, nodes[:3])[0] for k in keys}
    assert all(before[k] == after[k] for k in keys if before[k] != "d")
    assert len(set(rendezvous_nodes("k", nodes, 3))) == 3

    old, new = [jump_hash(k, 10) for k in keys], [jump_hash(k, 11) for k in keys]
    assert all(300 < c < 500 for c in Counter(old).values()) and set(old) == set(range(10))
    assert all(a == b or b == 10 for a, b in zip(old, new, strict=True))

    placement = assign_bounded(keys, HashRing(nodes, vnodes=5), overload=1.1)
    assert len(placement) == len(keys)
    assert max(Counter(placement.values()).values()) <= math.ceil(1.1 * 1_000)
    assert assign_bounded([], HashRing(nodes)) == {}


def test_crdts_converge_in_any_order() -> None:
    counters = [PNCounter(name) for name in "abc"]
    for counter, amount in zip(counters, (5, -3, 7), strict=True):
        counter.add(amount)
    registers = [LWWRegister(name) for name in "abc"]
    for register, stamp in zip(registers, (1, 2, 2), strict=True):
        register.set(f"from-{register.replica}", stamp)
    for order in permutations(range(3)):
        total, register = PNCounter("x"), LWWRegister("x")
        for i in (*order, *order):  # duplicated delivery must be harmless
            total.merge(counters[i])
            register.merge(registers[i])
        assert total.value == 9
        assert register.value == "from-c"


def test_orset_add_wins_over_concurrent_remove() -> None:
    a, b = ORSet(), ORSet()
    a.add("x")
    b.merge(a)
    b.remove("x")
    a.add("x")
    a.merge(b)
    b.merge(a)
    assert a.items() == b.items() == {"x"}
    a.remove("x")
    b.merge(a)
    assert "x" not in b
    b.remove("never added")


@pytest.mark.parametrize("size", [1, 2, 3, 5, 8, 13])
def test_merkle_tree(size: int) -> None:
    blocks = [f"block-{i}".encode() for i in range(size)]
    tree = MerkleTree(blocks)
    for i, block in enumerate(blocks):
        assert verify(block, tree.proof(i), tree.root)
        assert not verify(b"forged", tree.proof(i), tree.root)
        changed = blocks[:]
        changed[i] = b"changed"
        changed[0] = b"changed"
        assert differing_leaves(tree, MerkleTree(changed)) == sorted({0, i})
    assert differing_leaves(tree, tree) == []
    with pytest.raises(IndexError):
        tree.proof(size)
    with pytest.raises(ValueError):
        MerkleTree([])


def test_gossip() -> None:
    rng = random.Random(1)
    small, large = gossip_rounds(100, 3, rng), gossip_rounds(10_000, 3, rng)
    assert large < 3 * small  # 100 times the nodes, only a few more rounds
    assert gossip_rounds(1, 1, rng) == 0
    assert gossip_rounds(200, 3, rng, loss=0.5) < 30


def test_phi_detector() -> None:
    detector = PhiAccrualDetector()
    assert detector.phi(100) == 0
    for second in range(20):
        detector.heartbeat(second + 0.1 * (second % 2))
    levels = [detector.phi(19 + delay) for delay in (0.5, 1.5, 2, 60)]
    assert levels == sorted(levels)
    assert levels[0] < 1 and levels[2] > 8


def test_quorums() -> None:
    strong, weak = QuorumStore(3, r=2, w=2), QuorumStore(3, r=1, w=1)
    assert strong.strongly_consistent and not weak.strongly_consistent
    for store in (strong, weak):
        store.put("k", "v")
    assert strong.get("k") == "v"
    assert weak.get("k") is None  # stale read
    weak.anti_entropy()
    assert weak.get("k") == "v"
    assert strong.replicas[2]["k"].value == "v"  # read repair
    strong.down = {0}
    strong.put("k", "v2")
    strong.down = {1}
    assert strong.get("k") == "v2"
    strong.down = {0, 1}
    with pytest.raises(QuorumError):
        strong.put("k", "x")
    with pytest.raises(QuorumError):
        strong.get("k")


def test_exercises() -> None:
    versions = [{"a": 1}, {"a": 2}, {"a": 1, "b": 1}]
    assert resolve_siblings(versions) == versions[1:]
    assert quorum_availability(3, 2, 0.99) == pytest.approx(0.999702)
    assert quorum_availability(3, 0, 0.5) == 1
    left = {str(i): "same" for i in range(500)}
    right = {**left, "7": "changed", "new": "x"}
    assert keys_to_sync(left, right) == {"7", "new"}
    assert keys_to_sync(left, left) == set()
