# Level 7: graph algorithms

| Question | Function | Cost |
|---|---|---|
| Fewest hops? | `bfs_distances` | O(V + E) |
| What forms a cycle? | `strongly_connected_components` | O(V + E) |
| Two compatible groups? | `two_coloring` | O(V + E) |
| Cheapest path, weights >= 0? | `dijkstra`, `shortest_path` | O((V + E) log V) |
| Same, with a good distance estimate? | `a_star` | Usually far fewer nodes |
| Negative weights? | `bellman_ford` | O(V x E) |
| All pairs, small graph? | `floyd_warshall` | O(V^3) |
| Cheapest way to connect everything? | `kruskal` (sparse), `prim` (dense) | O(E log V) |
| Valid order, parallel waves? | `topological_layers` | O(V + E) |
| Lower bound on total duration? | `critical_path` | O(V + E) |

`representations/graph_model.py` is an adjacency map. A matrix needs O(V^2) memory: 100,000 nodes
as 8-byte floats is 80 GB.

**When not to use.** Do not load a graph into memory if one indexed or recursive SQL query answers
the question. A minimum spanning tree has no redundancy, so it is a cost baseline, not a network
design: any single link failure splits it.

**Enterprise scenario.** Service dependencies form a graph: strongly connected components show
what cannot be deployed independently, and BFS on the reversed graph gives the blast radius. The
dependency analyzer capstone does both.

## Exercises (`exercises/graph_solutions.py`)

1. Count islands in a grid.
2. Order migration steps under "a before b" rules, and detect contradictions.
3. Compute how long a broadcast takes to reach every node.
4. Find the cheapest route using at most k hops. Why does plain Dijkstra fail here?
