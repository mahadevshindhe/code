"""Consistent hashing with virtual nodes and replica placement."""

from bisect import bisect, insort

from stable_hash import stable_hash


class HashRing:
    """Adding or removing one of N nodes moves about 1/N of keys; ``hash % N`` moves nearly all.

    Lookup O(log(N * vnodes)). More virtual nodes give smoother balance but a larger ring;
    ``weight`` scales them for bigger machines.
    """

    def __init__(self, nodes: tuple[str, ...] | list[str] = (), vnodes: int = 128) -> None:
        if vnodes < 1:
            raise ValueError("vnodes must be at least 1")
        self._vnodes = vnodes
        self._weights: dict[str, int] = {}
        self._ring: list[tuple[int, str]] = []
        for node in nodes:
            self.add(node)

    @property
    def nodes(self) -> set[str]:
        return set(self._weights)

    def add(self, node: str, weight: int = 1) -> None:
        if node in self._weights:
            raise ValueError(f"node already present: {node}")
        if weight < 1:
            raise ValueError("weight must be at least 1")
        self._weights[node] = weight
        for i in range(self._vnodes * weight):
            insort(self._ring, (stable_hash(f"{node}#{i}"), node))

    def remove(self, node: str) -> None:
        del self._weights[node]
        self._ring = [point for point in self._ring if point[1] != node]

    def node_for(self, key: str) -> str:
        return self.nodes_for(key, 1)[0]

    def nodes_for(self, key: str, replicas: int) -> list[str]:
        """Return the first ``replicas`` distinct nodes clockwise from the key."""
        if not 1 <= replicas <= len(self._weights):
            raise ValueError(f"cannot place {replicas} replicas on {len(self._weights)} nodes")
        start = bisect(self._ring, (stable_hash(key), ""))
        chosen: dict[str, None] = {}  # ordered set
        for offset in range(len(self._ring)):
            chosen.setdefault(self._ring[(start + offset) % len(self._ring)][1])
            if len(chosen) == replicas:
                break
        return list(chosen)
