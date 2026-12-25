"""Shortest-path algorithms. Choose by edge weights and by how many sources you need."""

import math
from collections.abc import Callable

from graph_model import Graph, N
from heaps import IndexedHeap


class NegativeCycleError(ValueError):
    """A reachable cycle has negative total weight, so no shortest path exists."""


def a_star(
    graph: Graph[N], start: N, goal: N, heuristic: Callable[[N], float]
) -> tuple[float, list[N]] | None:
    """Return ``(cost, path)`` or None if unreachable. Weights must be non-negative.

    The heuristic must never overestimate the remaining cost. A good one explores far fewer
    nodes; a constant 0 turns this into Dijkstra. O((V + E) log V) with a consistent heuristic.
    """
    costs: dict[N, float] = {start: 0.0}
    previous: dict[N, N] = {}
    frontier: IndexedHeap[N, float] = IndexedHeap()
    frontier.set(start, heuristic(start))
    while frontier:
        node, _ = frontier.pop_min()
        if node == goal:
            path = [node]
            while path[-1] != start:
                path.append(previous[path[-1]])
            return costs[goal], path[::-1]
        for neighbor, weight in graph.neighbors(node).items():
            if weight < 0:
                raise ValueError("negative edge weight; use bellman_ford")
            cost = costs[node] + weight
            if cost < costs.get(neighbor, math.inf):
                costs[neighbor] = cost
                previous[neighbor] = node
                frontier.set(neighbor, cost + heuristic(neighbor))
    return None


def shortest_path(graph: Graph[N], start: N, goal: N) -> tuple[float, list[N]] | None:
    """Dijkstra between two nodes."""
    return a_star(graph, start, goal, lambda _: 0.0)


def dijkstra(graph: Graph[N], start: N) -> dict[N, float]:
    """Distance to every reachable node for non-negative weights. O((V + E) log V)."""
    distances: dict[N, float] = {}
    best: dict[N, float] = {start: 0.0}
    frontier: IndexedHeap[N, float] = IndexedHeap()
    frontier.set(start, 0.0)
    while frontier:
        node, distance = frontier.pop_min()
        distances[node] = distance
        for neighbor, weight in graph.neighbors(node).items():
            if weight < 0:
                raise ValueError("negative edge weight; use bellman_ford")
            if distance + weight < best.get(neighbor, math.inf):
                best[neighbor] = distance + weight
                frontier.set(neighbor, distance + weight)
    return distances


def bellman_ford(graph: Graph[N], start: N) -> dict[N, float]:
    """Allows negative weights and detects negative cycles. O(V * E).

    Distance-vector routing (RIP) is a distributed form of the same relaxation.
    """
    if start not in graph:
        raise KeyError(start)
    distances: dict[N, float] = {start: 0.0}
    for _ in range(len(graph)):
        changed = False
        for source, target, weight in graph.edges():
            if source in distances and distances[source] + weight < distances.get(target, math.inf):
                distances[target] = distances[source] + weight
                changed = True
        if not changed:
            return distances
    raise NegativeCycleError("negative cycle reachable from start")


def floyd_warshall(graph: Graph[N]) -> dict[N, dict[N, float]]:
    """All-pairs distances. O(V^3) time, O(V^2) space: a few hundred nodes at most."""
    order, distance = graph.to_matrix()
    for k in range(len(order)):
        pivot = distance[k][:]
        for row in distance:
            through = row[k]
            if through < math.inf:
                for j, onward in enumerate(pivot):
                    if through + onward < row[j]:
                        row[j] = through + onward
    if any(distance[i][i] < 0 for i in range(len(order))):
        raise NegativeCycleError("graph contains a negative cycle")
    return {node: dict(zip(order, distance[i], strict=True)) for i, node in enumerate(order)}


if __name__ == "__main__":
    latency = Graph.from_edges(
        [("eu", "us", 80.0), ("us", "ap", 150.0), ("eu", "me", 60.0), ("me", "ap", 90.0)],
        directed=False,
    )
    print("eu -> ap:", shortest_path(latency, "eu", "ap"))
