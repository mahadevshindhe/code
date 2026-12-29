# Graph basics

A graph is a set of **vertices** joined by **edges**. Use one whenever a problem is about things and the relationships between them: cities and roads, courses and prerequisites, words one letter apart.

```
undirected        directed          weighted
0 --- 1           0 --> 1           0 --5-- 1
|     |           ^     |           |       |
2 --- 3           2 <-- 3           2       1
```

## Vocabulary

| Term | Meaning |
|---|---|
| Degree | Number of edges at a vertex. Directed graphs have in-degree and out-degree |
| Path | Vertices joined by consecutive edges |
| Cycle | A path that returns to its start without reusing an edge |
| Connected component | A maximal group of vertices that can reach each other (undirected) |
| DAG | A directed graph with no cycle |
| Tree | A connected undirected graph with no cycle. It has exactly V - 1 edges |
| Dense, sparse | E close to V², or E close to V |

## Representations

| | Space | Is u-v an edge? | List neighbours of u | Use when |
|---|---|---|---|---|
| Adjacency list | O(V + E) | O(degree) | O(degree) | Almost always |
| Adjacency matrix | O(V²) | O(1) | O(V) | Small or dense graph, Floyd-Warshall |
| Edge list | O(E) | O(E) | O(E) | Kruskal, Bellman-Ford, Union-Find |

## Template

```java
static List<List<Integer>> build(int n, int[][] edges, boolean directed) {
    List<List<Integer>> adj = new ArrayList<>();
    for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
    for (int[] e : edges) {
        adj.get(e[0]).add(e[1]);
        if (!directed) adj.get(e[1]).add(e[0]);
    }
    return adj;
}
```

If vertices are strings, use `Map<String, List<String>>`.

## Common mistakes

- Adding only one direction for an undirected edge.
- Vertices numbered from 1 with arrays of size `n`. Allocate `n + 1`.
- Forgetting vertices that have no edges.
- Building a matrix for 100,000 vertices.

Lab: [Lab01Representations](../labs/src/main/java/com/graphs/labs/Lab01Representations.java)
