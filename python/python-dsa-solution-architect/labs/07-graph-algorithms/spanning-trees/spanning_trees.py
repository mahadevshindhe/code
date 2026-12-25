"""Minimum spanning trees of undirected graphs, e.g. cheapest network backbone."""

from graph_model import Graph, N
from heaps import IndexedHeap
from union_find import UnionFind


def _require_undirected(graph: Graph[N]) -> None:
    if graph.directed:
        raise ValueError("spanning trees need an undirected graph")


def kruskal(graph: Graph[N]) -> list[tuple[N, N, float]]:
    """Cheapest edge first, skipping cycles. O(E log E). Yields a forest if disconnected."""
    _require_undirected(graph)
    components: UnionFind[N] = UnionFind()
    ordered = sorted(graph.edges(), key=lambda edge: edge[2])
    return [edge for edge in ordered if components.union(edge[0], edge[1])]


def prim(graph: Graph[N]) -> list[tuple[N, N, float]]:
    """Grow each tree from a node. O(E log V); better than Kruskal on dense graphs."""
    _require_undirected(graph)
    tree: list[tuple[N, N, float]] = []
    visited: set[N] = set()
    for root in graph:
        if root in visited:
            continue
        parent: dict[N, N] = {}
        best: dict[N, float] = {}
        frontier: IndexedHeap[N, float] = IndexedHeap()
        frontier.set(root, 0.0)
        while frontier:
            node, weight = frontier.pop_min()
            visited.add(node)
            if node in parent:
                tree.append((parent[node], node, weight))
            for neighbor, cost in graph.neighbors(node).items():
                if neighbor not in visited and (neighbor not in best or cost < best[neighbor]):
                    best[neighbor], parent[neighbor] = cost, node
                    frontier.set(neighbor, cost)
    return tree
