# Pattern recognition

## Clue to pattern

| The problem says | Try | Doc |
|---|---|---|
| Fewest moves, minimum steps, equal cost | BFS | [02](02-bfs.md) |
| Spreads each minute, distance to the nearest X | Multi-source BFS | [02](02-bfs.md) |
| Count islands, regions or groups | DFS, BFS or Union-Find | [03](03-dfs.md) |
| Regions touching or not touching the edge | Search from the border | [10](10-grids-and-implicit-graphs.md) |
| Split into two groups, conflicting pairs | Bipartite check | [04](04-cycles-and-bipartite.md) |
| Can it finish? Does it loop forever? | Directed cycle detection | [04](04-cycles-and-bipartite.md) |
| Prerequisites, order, dependencies | Topological sort | [05](05-topological-sort.md) |
| Merge accounts, "same as", edges arriving over time | Union-Find | [06](06-union-find.md) |
| Which edge is redundant? | Union-Find | [06](06-union-find.md) |
| Cheapest or fastest route, costs differ | Dijkstra | [07](07-shortest-paths.md) |
| Smallest worst step along a route | Dijkstra with max | [07](07-shortest-paths.md) |
| At most K stops | Bellman-Ford with K + 1 passes | [07](07-shortest-paths.md) |
| Some moves are free, others cost 1 | 0-1 BFS | [07](07-shortest-paths.md) |
| Distances between all pairs, small n | Floyd-Warshall | [07](07-shortest-paths.md) |
| Connect everything as cheaply as possible | Minimum spanning tree | [08](08-minimum-spanning-tree.md) |
| Critical link, single point of failure | Bridges, cut vertices | [09](09-connectivity.md) |
| One-way links, groups that can all reach each other | SCCs | [09](09-connectivity.md) |

## Decision guide

```
Do you need an ordering of dependencies?      yes -> topological sort
Do you need the shortest or cheapest route?
    equal costs                               -> BFS
    costs 0 or 1                              -> 0-1 BFS
    non-negative costs                        -> Dijkstra
    negative costs or an edge limit           -> Bellman-Ford
    every pair, small n                       -> Floyd-Warshall
Connect everything at minimum total cost?     -> MST
Only grouping or reachability?
    fixed graph                               -> DFS or BFS
    edges keep arriving                       -> Union-Find
What breaks if one thing is removed?          -> bridges, cut vertices
```

## What the input size suggests

| Size | Usually fast enough |
|---|---|
| V up to about 400 | O(V³) |
| V up to a few thousand | O(V²) |
| V and E up to about 10⁵ | O(E log V) or O(V + E) |

## Before you code

1. What is a vertex? What is an edge?
2. Directed or undirected? Weighted? Can weights be negative?
3. Can it be disconnected? Can there be self-loops or parallel edges?
4. Are vertices numbered from 0 or from 1?
5. What should an unreachable target return?
