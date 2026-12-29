# Bridges, cut vertices and strongly connected components

| Term | Graph | Meaning |
|---|---|---|
| Bridge | Undirected | An edge whose removal disconnects something |
| Articulation point (cut vertex) | Undirected | A vertex whose removal disconnects something |
| Strongly connected component (SCC) | Directed | A maximal group where every vertex can reach every other |

**Use it when** you see "single point of failure", "critical connection", or directed groups that can all reach each other.

```
0 --- 1
 \   /           bridges: 1-3, 3-4
   2             cut vertices: 1, 3
1 --- 3 --- 4
```

## The low-link idea

Run one DFS and record two numbers per vertex:

- `disc[u]`: when `u` was discovered.
- `low[u]`: the earliest discovery time reachable from `u`'s subtree using at most one back edge.

For a DFS tree edge `u -> v`:

- **Bridge:** `low[v] > disc[u]`. The subtree of `v` has no other way back.
- **Cut vertex:** `low[v] >= disc[u]` and `u` is not the root. The root is a cut vertex when it has more than one DFS child.

```java
static void findBridges(List<List<Integer>> adj, int u, int parent, int[] time,
                        int[] disc, int[] low, List<int[]> bridges) { // assumes no parallel edges
    disc[u] = low[u] = ++time[0]; // 0 means unseen
    for (int v : adj.get(u)) {
        if (v == parent) continue;
        if (disc[v] != 0) {
            low[u] = Math.min(low[u], disc[v]);
        } else {
            findBridges(adj, v, u, time, disc, low, bridges);
            low[u] = Math.min(low[u], low[v]);
            if (low[v] > disc[u]) bridges.add(new int[] {u, v});
        }
    }
}
```

## SCCs

Tarjan's algorithm uses the same numbers plus a stack. When `low[u] == disc[u]`, everything above `u` on the stack, together with `u`, is one SCC. Only consider neighbours that are still on the stack.

Shrinking each SCC to a single vertex always gives a DAG. That turns many hard directed problems into easy ones, for example counting components with in-degree 0.

All O(V + E).

## Common mistakes

- Mixing up `>` for bridges and `>=` for cut vertices.
- Forgetting the special case for the root.
- Skipping the parent by vertex when parallel edges exist. Skip by edge id.
- In SCCs, updating `low` from a vertex that already belongs to a finished component.

Lab: [Lab08Connectivity](../labs/src/main/java/com/graphs/labs/Lab08Connectivity.java)
