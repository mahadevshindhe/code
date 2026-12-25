"""Graph representations and conversions."""

import math
from collections.abc import Hashable, Iterable, Iterator
from typing import Generic, TypeVar

N = TypeVar("N", bound=Hashable)


class Graph(Generic[N]):
    """Weighted adjacency map; O(V + E) space, O(1) expected edge lookup.

    Prefer the matrix form only for dense graphs or all-pairs work, as it needs O(V^2) space.
    Parallel edges are not kept: re-adding an edge replaces its weight.
    """

    def __init__(self, *, directed: bool = True) -> None:
        self.directed = directed
        self._adjacency: dict[N, dict[N, float]] = {}

    @classmethod
    def from_edges(
        cls, edges: Iterable[tuple[N, N] | tuple[N, N, float]], *, directed: bool = True
    ) -> "Graph[N]":
        graph: Graph[N] = cls(directed=directed)
        for edge in edges:
            graph.add_edge(*edge)
        return graph

    def __contains__(self, node: object) -> bool:
        return node in self._adjacency

    def __iter__(self) -> Iterator[N]:
        return iter(self._adjacency)

    def __len__(self) -> int:
        return len(self._adjacency)

    def add_node(self, node: N) -> None:
        self._adjacency.setdefault(node, {})

    def add_edge(self, source: N, target: N, weight: float = 1.0) -> None:
        self.add_node(source)
        self.add_node(target)
        self._adjacency[source][target] = weight
        if not self.directed:
            self._adjacency[target][source] = weight

    def neighbors(self, node: N) -> dict[N, float]:
        """Return ``{neighbor: weight}``; raises KeyError for an unknown node."""
        return self._adjacency[node]

    def edges(self) -> Iterator[tuple[N, N, float]]:
        """Yield edges; an undirected edge appears once in each direction."""
        for source, targets in self._adjacency.items():
            for target, weight in targets.items():
                yield source, target, weight

    def reversed(self) -> "Graph[N]":
        """Return a copy with every edge flipped, e.g. "depends on" into "is used by"."""
        flipped: Graph[N] = Graph(directed=self.directed)
        for node in self:
            flipped.add_node(node)
        for source, target, weight in self.edges():
            flipped.add_edge(target, source, weight)
        return flipped

    def to_matrix(self) -> tuple[list[N], list[list[float]]]:
        """Return node order and a distance matrix (0 on the diagonal, inf for no edge)."""
        order = list(self)
        position = {node: i for i, node in enumerate(order)}
        matrix = [
            [0.0 if i == j else math.inf for j in range(len(order))] for i in range(len(order))
        ]
        for source, target, weight in self.edges():
            if source != target or weight < 0:
                matrix[position[source]][position[target]] = weight
        return order, matrix
