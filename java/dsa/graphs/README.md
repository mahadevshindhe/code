# Graphs

Learn graph algorithms, see them working, then practise until you recognise them in new problems.

| Folder | What it is for |
|---|---|
| [docs](docs/) | Short pages: when to use a technique, a Java template, complexity, common mistakes |
| [labs](labs/README.md) | 8 worked implementations with passing tests |
| [problems](problems/README.md) | 32 problems for you to solve, with hints, failing tests and a progress checklist |

## Study order

| Step | Read | Lab | Then solve |
|---|---|---|---|
| 1 | [Graph basics](docs/01-graph-basics.md) | 01 | |
| 2 | [BFS](docs/02-bfs.md), [DFS](docs/03-dfs.md), [Grids and implicit graphs](docs/10-grids-and-implicit-graphs.md) | 02 | Traversal and grids; BFS |
| 3 | [Cycles and bipartite](docs/04-cycles-and-bipartite.md) | 03 | Cycles and bipartite graphs |
| 4 | [Topological sort](docs/05-topological-sort.md) | 04 | Topological sort |
| 5 | [Union-Find](docs/06-union-find.md) | 05 | Union-Find |
| 6 | [Shortest paths](docs/07-shortest-paths.md) | 06 | Weighted shortest paths |
| 7 | [Minimum spanning tree](docs/08-minimum-spanning-tree.md) | 07 | Minimum spanning trees |
| 8 | [Connectivity](docs/09-connectivity.md) | 08 | Bridges, cut vertices and SCCs |

Keep [pattern recognition](docs/pattern-recognition.md) open while you solve.

## Commands

Needs JDK 21 or newer and Maven. Run from this folder.

```
mvn -q -pl labs test
mvn -q -pl problems test "-Dtest=NumberOfIslandsTest"
```

A plain `mvn test` reports failures until every practice problem is solved. That is expected.
