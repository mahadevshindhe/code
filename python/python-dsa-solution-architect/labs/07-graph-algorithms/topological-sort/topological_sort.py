"""Ordering of directed acyclic graphs. Edges mean "must come before"."""

from collections.abc import Mapping

from graph_model import Graph, N


class CycleError(ValueError):
    """The graph has a cycle, so no valid order exists."""


def topological_layers(graph: Graph[N]) -> list[list[N]]:
    """Kahn's algorithm by waves: everything within a layer can run in parallel. O(V + E)."""
    incoming = dict.fromkeys(graph, 0)
    for _, target, _ in graph.edges():
        incoming[target] += 1
    layers: list[list[N]] = []
    layer = [node for node, count in incoming.items() if count == 0]
    while layer:
        layers.append(layer)
        following: list[N] = []
        for node in layer:
            for target in graph.neighbors(node):
                incoming[target] -= 1
                if incoming[target] == 0:
                    following.append(target)
        layer = following
    if sum(map(len, layers)) != len(graph):
        stuck = [node for node, count in incoming.items() if count > 0]
        raise CycleError(f"cycle involving or upstream of: {stuck}")
    return layers


def topological_order(graph: Graph[N]) -> list[N]:
    return [node for layer in topological_layers(graph) for node in layer]


def critical_path(graph: Graph[N], durations: Mapping[N, float]) -> tuple[float, list[N]]:
    """Longest duration-weighted chain: the lower bound on finishing time however many workers."""
    finish: dict[N, float] = {}
    previous: dict[N, N] = {}
    for node in topological_order(graph):
        finish[node] = finish.get(node, 0.0) + durations[node]
        for target in graph.neighbors(node):
            if target not in finish or finish[node] > finish[target]:
                finish[target], previous[target] = finish[node], node
    if not finish:
        return 0.0, []
    path = [max(finish, key=lambda node: finish[node])]
    while path[-1] in previous:
        path.append(previous[path[-1]])
    return finish[path[0]], path[::-1]
