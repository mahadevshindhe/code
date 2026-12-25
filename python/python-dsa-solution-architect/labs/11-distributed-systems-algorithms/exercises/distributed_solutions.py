"""Solutions to the level 11 exercises (problem statements are in the level README)."""

from collections.abc import Collection, Mapping
from math import comb

from logical_clocks import Order, compare
from merkle_tree import bucket_tree, differing_leaves
from stable_hash import stable_hash


def resolve_siblings(versions: Collection[Mapping[str, int]]) -> list[Mapping[str, int]]:
    """Drop versions that another one supersedes; what remains conflicts and needs merging."""
    return [v for v in versions if all(compare(v, o) is not Order.BEFORE for o in versions)]


def quorum_availability(replicas: int, needed: int, node_availability: float) -> float:
    """Probability that at least ``needed`` replicas are up, assuming independent failures."""
    p = node_availability
    return sum(
        comb(replicas, up) * p**up * (1 - p) ** (replicas - up)
        for up in range(needed, replicas + 1)
    )


def keys_to_sync(a: Mapping[str, str], b: Mapping[str, str], buckets: int = 64) -> set[str]:
    """Keys that differ between replicas, inspecting only buckets whose hashes differ."""
    suspects = set(differing_leaves(bucket_tree(a, buckets), bucket_tree(b, buckets)))
    return {
        key
        for key in a.keys() | b.keys()
        if stable_hash(key) % buckets in suspects and a.get(key) != b.get(key)
    }
