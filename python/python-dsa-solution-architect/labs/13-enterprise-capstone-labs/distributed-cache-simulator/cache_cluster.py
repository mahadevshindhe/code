"""Cache cluster: consistent hashing across nodes, LRU within each node."""

from collections.abc import Callable, Iterable
from dataclasses import dataclass

from hash_ring import HashRing
from lru_cache import LRUCache


@dataclass
class Stats:
    hits: int = 0
    misses: int = 0
    evictions: int = 0

    @property
    def hit_ratio(self) -> float:
        requests = self.hits + self.misses
        return self.hits / requests if requests else 0.0


class CacheCluster:
    """Cache-aside reads with optional replication.

    Replicas survive one node failure without a miss storm, but divide usable capacity.
    """

    def __init__(self, nodes: Iterable[str], node_capacity: int, replicas: int = 1) -> None:
        self._capacity = node_capacity
        self._replicas = replicas
        self._ring = HashRing()
        self._caches: dict[str, LRUCache[str, str]] = {}
        self.stats = Stats()
        for node in nodes:
            self.add_node(node)

    def add_node(self, node: str) -> None:
        """Join empty: keys that move here miss once, then refill."""
        self._ring.add(node)
        self._caches[node] = LRUCache(self._capacity)

    def fail_node(self, node: str) -> None:
        """Lose a node and its contents."""
        self._ring.remove(node)
        del self._caches[node]

    def _owners(self, key: str) -> list[LRUCache[str, str]]:
        count = min(self._replicas, len(self._caches))
        return [self._caches[node] for node in self._ring.nodes_for(key, count)]

    def get_or_load(self, key: str, load: Callable[[str], str]) -> str:
        """Return the cached value, or load it and populate every owner."""
        owners = self._owners(key)
        for cache in owners:
            value = cache.get(key)
            if value is not None:
                self.stats.hits += 1
                return value
        self.stats.misses += 1
        value = load(key)
        for cache in owners:
            self.stats.evictions += cache.put(key, value) is not None
        return value

    def invalidate(self, key: str) -> None:
        """Call after the source of truth changes.

        Purges every node, since ownership may have moved while an old copy stayed behind.
        """
        for cache in self._caches.values():
            cache.remove(key)


if __name__ == "__main__":
    cluster = CacheCluster(["a", "b", "c"], node_capacity=1_000)
    keys = [f"user:{i}" for i in range(1_500)]
    for label, action in (("cold", None), ("warm", None), ("node added", "add")):
        if action:
            cluster.add_node("d")
        cluster.stats = Stats()
        for key in keys:
            cluster.get_or_load(key, str.upper)
        print(f"{label:12} hit ratio {cluster.stats.hit_ratio:.1%}")
