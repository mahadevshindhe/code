import math
import random
from itertools import pairwise

import pytest
from graph_model import Graph
from graph_solutions import (
    broadcast_time,
    cheapest_within_hops,
    count_islands,
    migration_order,
)
from shortest_paths import (
    NegativeCycleError,
    a_star,
    bellman_ford,
    dijkstra,
    floyd_warshall,
    shortest_path,
)
from spanning_trees import kruskal, prim
from topological_sort import CycleError, critical_path, topological_layers, topological_order
from traversal import bfs_distances, dfs, strongly_connected_components, two_coloring
from union_find import UnionFind


def random_graph(rng: random.Random, *, directed: bool = True, low: int = 0) -> Graph[int]:
    graph: Graph[int] = Graph(directed=directed)
    size = rng.randint(1, 9)
    for node in range(size):
        graph.add_node(node)
    for _ in range(rng.randrange(size * 3)):
        a, b = rng.randrange(size), rng.randrange(size)
        if a != b:
            graph.add_edge(a, b, rng.randint(low, 9))
    return graph


def test_graph_model() -> None:
    graph: Graph[str] = Graph.from_edges([("a", "b", 2.0), ("b", "c", 1.0)])
    assert dict(graph.neighbors("a")) == {"b": 2.0}
    assert set(graph.reversed().edges()) == {("b", "a", 2.0), ("c", "b", 1.0)}
    assert graph.to_matrix() == (
        ["a", "b", "c"],
        [[0, 2, math.inf], [math.inf, 0, 1], [math.inf, math.inf, 0]],
    )
    with pytest.raises(KeyError):
        graph.neighbors("missing")


def test_traversal() -> None:
    graph = Graph.from_edges([(1, 2), (1, 3), (2, 4), (3, 4), (4, 1)])
    assert bfs_distances(graph, 1) == {1: 0, 2: 1, 3: 1, 4: 2}
    assert list(dfs(graph, 1)) == [1, 2, 4, 3]


def test_scc_matches_mutual_reachability() -> None:
    rng = random.Random(1)
    for _ in range(200):
        graph = random_graph(rng)
        reach = {node: set(bfs_distances(graph, node)) for node in graph}
        expected = {frozenset(m for m in reach[n] if n in reach[m]) for n in graph}
        components = strongly_connected_components(graph)
        assert {frozenset(c) for c in components} == expected
        assert sum(map(len, components)) == len(graph)
        # reverse topological order: edges only point to earlier components
        position = {node: i for i, c in enumerate(components) for node in c}
        assert all(position[a] >= position[b] for a, b, _ in graph.edges())
    deep = Graph.from_edges(pairwise(range(20_000)))
    assert len(strongly_connected_components(deep)) == 20_000


def test_two_coloring() -> None:
    square = Graph.from_edges([(1, 2), (2, 3), (3, 4), (4, 1)], directed=False)
    colors = two_coloring(square)
    assert colors is not None and all(colors[a] != colors[b] for a, b, _ in square.edges())
    assert two_coloring(Graph.from_edges([(1, 2), (2, 3), (3, 1)], directed=False)) is None


def test_shortest_path_algorithms_agree() -> None:
    rng = random.Random(2)
    for _ in range(200):
        graph = random_graph(rng)
        everything = floyd_warshall(graph)
        for start in graph:
            expected = {n: d for n, d in everything[start].items() if d < math.inf}
            assert dijkstra(graph, start) == expected == bellman_ford(graph, start)
            for goal in graph:
                found = shortest_path(graph, start, goal)
                if goal not in expected:
                    assert found is None
                    continue
                assert found is not None
                cost, path = found
                assert (path[0], path[-1]) == (start, goal)
                assert (
                    cost == expected[goal] == sum(graph.neighbors(a)[b] for a, b in pairwise(path))
                )


def test_negative_weights() -> None:
    rng = random.Random(3)
    outcomes = set()
    for _ in range(300):
        graph = random_graph(rng, low=-2)
        try:
            everything = floyd_warshall(graph)
        except NegativeCycleError:
            outcomes.add("cycle")
            with pytest.raises(NegativeCycleError):
                for start in graph:
                    bellman_ford(graph, start)
            continue
        outcomes.add("fine")
        for start in graph:
            expected = {n: d for n, d in everything[start].items() if d < math.inf}
            assert bellman_ford(graph, start) == expected
    assert outcomes == {"cycle", "fine"}
    negative = Graph.from_edges([("a", "b", -1.0)])
    with pytest.raises(ValueError):
        dijkstra(negative, "a")
    with pytest.raises(KeyError):
        bellman_ford(negative, "zzz")


def test_a_star_explores_less_than_dijkstra() -> None:
    size = 15
    grid: Graph[tuple[int, int]] = Graph(directed=False)
    for x in range(size):
        for y in range(size):
            if x:
                grid.add_edge((x, y), (x - 1, y))
            if y:
                grid.add_edge((x, y), (x, y - 1))
    goal = (size - 1, size // 2)
    visits = {"a*": 0, "dijkstra": 0}

    def manhattan(node: tuple[int, int]) -> float:
        visits["a*"] += 1
        return abs(node[0] - goal[0]) + abs(node[1] - goal[1])

    def zero(_: tuple[int, int]) -> float:
        visits["dijkstra"] += 1
        return 0

    guided, blind = a_star(grid, (0, 7), goal, manhattan), a_star(grid, (0, 7), goal, zero)
    assert guided is not None and blind is not None
    assert guided[0] == blind[0] == 14
    assert visits["a*"] < visits["dijkstra"]


def test_spanning_trees_agree() -> None:
    rng = random.Random(4)
    for _ in range(200):
        graph = random_graph(rng, directed=False)
        first, second = kruskal(graph), prim(graph)
        assert sum(e[2] for e in first) == sum(e[2] for e in second)
        for tree in (first, second):
            sets: UnionFind[int] = UnionFind()
            assert all(sets.union(a, b) for a, b, _ in tree)  # acyclic
            assert all(sets.connected(a, b) for a, b, _ in graph.edges())  # spanning
    with pytest.raises(ValueError):
        kruskal(Graph.from_edges([(1, 2)]))


def test_topological_sort() -> None:
    graph = Graph.from_edges([("db", "api"), ("cache", "api"), ("api", "web")])
    assert topological_layers(graph) == [["db", "cache"], ["api"], ["web"]]
    order = topological_order(graph)
    assert all(order.index(a) < order.index(b) for a, b, _ in graph.edges())
    durations = {"db": 5.0, "cache": 1.0, "api": 2.0, "web": 1.0}
    assert critical_path(graph, durations) == (8, ["db", "api", "web"])
    assert critical_path(Graph[str](), {}) == (0, [])
    graph.add_edge("web", "db")
    with pytest.raises(CycleError):
        topological_layers(graph)


def test_exercises() -> None:
    assert count_islands(["##..", "#..#", "...#"]) == 2
    assert count_islands([]) == 0
    assert migration_order(["c", "a", "b"], [("a", "b"), ("b", "c")]) == ["a", "b", "c"]
    assert migration_order([], [("a", "b"), ("b", "a")]) is None
    network = Graph.from_edges([("a", "b", 1.0), ("b", "c", 1.0), ("a", "c", 5.0)])
    assert broadcast_time(network, "a") == 2
    assert broadcast_time(network, "c") == math.inf
    assert [cheapest_within_hops(network, "a", "c", hops) for hops in (0, 1, 2)] == [math.inf, 5, 2]
