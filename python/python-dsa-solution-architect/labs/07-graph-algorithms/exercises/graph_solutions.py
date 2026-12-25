"""Solutions to the level 7 exercises (problem statements are in the level README)."""

import math
from collections.abc import Sequence

from graph_model import Graph
from shortest_paths import dijkstra
from topological_sort import CycleError, topological_order


def count_islands(grid: Sequence[str]) -> int:
    """Count 4-connected regions of ``#``. O(rows * columns)."""
    land = {(r, c) for r, row in enumerate(grid) for c, cell in enumerate(row) if cell == "#"}
    islands = 0
    while land:
        islands += 1
        stack = [land.pop()]
        while stack:
            r, c = stack.pop()
            for neighbor in ((r + 1, c), (r - 1, c), (r, c + 1), (r, c - 1)):
                if neighbor in land:
                    land.remove(neighbor)
                    stack.append(neighbor)
    return islands


def migration_order(steps: Sequence[str], before: Sequence[tuple[str, str]]) -> list[str] | None:
    """Order steps so that ``(a, b)`` puts a before b; None if the constraints conflict."""
    graph: Graph[str] = Graph.from_edges(before)
    for step in steps:
        graph.add_node(step)
    try:
        return topological_order(graph)
    except CycleError:
        return None


def broadcast_time(graph: Graph[str], origin: str) -> float:
    """Time until a message from ``origin`` has reached every node, or inf."""
    distances = dijkstra(graph, origin)
    return max(distances.values()) if len(distances) == len(graph) else math.inf


def cheapest_within_hops(graph: Graph[str], start: str, goal: str, max_hops: int) -> float:
    """Cheapest route using at most ``max_hops`` edges, or inf. O(max_hops * E).

    Bellman-Ford by rounds: reading the previous round's costs is what enforces the hop limit.
    """
    costs = {start: 0.0}
    for _ in range(max_hops):
        updated = dict(costs)
        for source, target, weight in graph.edges():
            if source in costs:
                updated[target] = min(updated.get(target, math.inf), costs[source] + weight)
        costs = updated
    return costs.get(goal, math.inf)
