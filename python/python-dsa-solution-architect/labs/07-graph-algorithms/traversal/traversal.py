"""Breadth-first and depth-first search, and what they reveal. All O(V + E)."""

from collections import deque
from collections.abc import Iterator

from graph_model import Graph, N


def bfs_distances(graph: Graph[N], start: N) -> dict[N, int]:
    """Fewest hops from ``start`` to each reachable node."""
    distances = {start: 0}
    queue = deque([start])
    while queue:
        node = queue.popleft()
        for neighbor in graph.neighbors(node):
            if neighbor not in distances:
                distances[neighbor] = distances[node] + 1
                queue.append(neighbor)
    return distances


def dfs(graph: Graph[N], start: N) -> Iterator[N]:
    """Yield nodes in depth-first preorder; iterative, so deep graphs are fine."""
    seen: set[N] = set()
    stack = [start]
    while stack:
        node = stack.pop()
        if node not in seen:
            seen.add(node)
            yield node
            stack.extend(n for n in reversed(graph.neighbors(node)) if n not in seen)


def strongly_connected_components(graph: Graph[N]) -> list[set[N]]:
    """Tarjan's algorithm, iterative; components come out in reverse topological order.

    In a dependency graph, any component larger than one node is a cycle to break up.
    """
    index: dict[N, int] = {}
    low: dict[N, int] = {}
    on_stack: set[N] = set()
    stack: list[N] = []
    components: list[set[N]] = []

    for root in graph:
        if root in index:
            continue
        index[root] = low[root] = len(index)
        stack.append(root)
        on_stack.add(root)
        work = [(root, iter(graph.neighbors(root)))]
        while work:
            node, neighbors = work[-1]
            for neighbor in neighbors:
                if neighbor not in index:
                    index[neighbor] = low[neighbor] = len(index)
                    stack.append(neighbor)
                    on_stack.add(neighbor)
                    work.append((neighbor, iter(graph.neighbors(neighbor))))
                    break
                if neighbor in on_stack:
                    low[node] = min(low[node], index[neighbor])
            else:
                work.pop()
                if work:
                    parent = work[-1][0]
                    low[parent] = min(low[parent], low[node])
                if low[node] == index[node]:
                    component: set[N] = set()
                    while node not in component:
                        member = stack.pop()
                        on_stack.discard(member)
                        component.add(member)
                    components.append(component)
    return components


def two_coloring(graph: Graph[N]) -> dict[N, int] | None:
    """Color an undirected graph with 0/1 so neighbors differ, or None if not bipartite."""
    colors: dict[N, int] = {}
    for start in graph:
        if start in colors:
            continue
        colors[start] = 0
        queue = deque([start])
        while queue:
            node = queue.popleft()
            for neighbor in graph.neighbors(node):
                if neighbor not in colors:
                    colors[neighbor] = 1 - colors[node]
                    queue.append(neighbor)
                elif colors[neighbor] == colors[node]:
                    return None
    return colors
