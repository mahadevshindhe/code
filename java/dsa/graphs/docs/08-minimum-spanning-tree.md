# Minimum spanning tree

The cheapest set of edges that connects every vertex of an undirected weighted graph. It always has exactly V - 1 edges.

**Use it when** you must connect everything at the lowest total cost.

```
0 --4-- 1            keep 0-2 (1), 1-2 (2), 1-3 (5)
|     / |            total 8
1   2   5
| /     |
2 --8-- 3
```

It is **not** the same as shortest paths. An MST minimises the total cost, so the route between two particular vertices may be longer than necessary.

## Kruskal

Sort the edges and keep each one that joins two separate groups.

```java
static long kruskal(int n, int[][] edges) {
    int[][] sorted = edges.clone();
    Arrays.sort(sorted, Comparator.comparingInt(e -> e[2]));
    int[] parent = new int[n];
    for (int i = 0; i < n; i++) parent[i] = i;
    long total = 0;
    int used = 0;
    for (int[] e : sorted) {
        int a = find(parent, e[0]);
        int b = find(parent, e[1]);
        if (a == b) continue;
        parent[a] = b;
        total += e[2];
        used++;
    }
    return used == n - 1 ? total : -1; // -1: disconnected
}

static int find(int[] parent, int x) {
    if (parent[x] != x) parent[x] = find(parent, parent[x]);
    return parent[x];
}
```

## Prim

Grow a single tree, always adding the cheapest edge that leaves it. It looks like Dijkstra, but the heap is ordered by **edge weight**, not by distance from the source.

| | Time | Best for |
|---|---|---|
| Kruskal | O(E log E) | Edge lists, sparse graphs |
| Prim with a heap | O(E log E) | Adjacency lists |
| Prim with an array | O(V²) | Dense graphs, such as every pair of points |

## Common mistakes

- Not checking for a disconnected graph.
- Generating and sorting every pair of points when array-based Prim avoids it.
- Missing the **virtual vertex** trick: a cost for starting at a vertex becomes an edge from an extra vertex.

Lab: [Lab07MinimumSpanningTree](../labs/src/main/java/com/graphs/labs/Lab07MinimumSpanningTree.java)
