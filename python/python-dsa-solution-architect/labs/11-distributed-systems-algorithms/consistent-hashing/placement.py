"""Alternatives to the hash ring in level 4: less memory or bounded load."""

import math
from collections.abc import Collection, Iterable

from hash_ring import HashRing
from stable_hash import stable_hash


def rendezvous_nodes(key: str, nodes: Collection[str], replicas: int = 1) -> list[str]:
    """Highest random weight: each node scores the key and the top scores win.

    O(nodes) per lookup but no ring to store and near-perfect balance. Ideal for small sets.
    """
    if not 1 <= replicas <= len(nodes):
        raise ValueError("replicas must be between 1 and the number of nodes")
    return sorted(nodes, key=lambda node: stable_hash(f"{node}\0{key}"), reverse=True)[:replicas]


def jump_hash(key: str, buckets: int) -> int:
    """Lamping-Veach jump hash: O(log n) time, no memory, minimal movement.

    Buckets are numbered, so only the last one can be removed: good for shards, not caches.
    """
    if buckets < 1:
        raise ValueError("buckets must be at least 1")
    state, bucket, candidate = stable_hash(key), -1, 0
    while candidate < buckets:
        bucket = candidate
        state = (state * 2862933555777941757 + 1) % 2**64
        candidate = int((bucket + 1) * (2**31 / ((state >> 33) + 1)))
    return bucket


def assign_bounded(keys: Iterable[str], ring: HashRing, overload: float = 1.25) -> dict[str, str]:
    """Consistent hashing with bounded loads: full nodes overflow to the next on the ring.

    No node takes more than ``ceil(overload * average)`` keys.
    """
    if overload < 1:
        raise ValueError("overload must be at least 1")
    items = list(keys)
    limit = math.ceil(overload * len(items) / len(ring.nodes))
    load = dict.fromkeys(ring.nodes, 0)
    placement: dict[str, str] = {}
    for key in items:
        node = next(n for n in ring.nodes_for(key, len(load)) if load[n] < limit)
        load[node] += 1
        placement[key] = node
    return placement
