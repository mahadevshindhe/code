# Cycles and bipartite graphs

## Undirected cycles

A visited neighbour that is not the vertex you came from closes a cycle. [Union-Find](06-union-find.md) also works: an edge whose ends are already connected closes a cycle.

## Directed cycles

Being visited is not enough. In this diamond, 3 is reached twice but there is no cycle:

```
0 --> 1 --> 3
|           ^
+---> 2 ----+
```

Track three states. Only an edge to a vertex that is still **in progress** is a cycle.

```java
static boolean hasCycle(List<List<Integer>> adj) {
    int[] state = new int[adj.size()]; // 0 unseen, 1 in progress, 2 done
    for (int u = 0; u < adj.size(); u++) {
        if (state[u] == 0 && visit(adj, u, state)) return true;
    }
    return false;
}

static boolean visit(List<List<Integer>> adj, int u, int[] state) {
    state[u] = 1;
    for (int v : adj.get(u)) {
        if (state[v] == 1 || (state[v] == 0 && visit(adj, v, state))) return true;
    }
    state[u] = 2;
    return false;
}
```

## Bipartite check

A graph is bipartite when its vertices split into two groups with every edge crossing between them. That holds exactly when there is no odd-length cycle.

**Use it when** you see "two teams", "two groups" or "conflicting pairs".

```java
static boolean isBipartite(List<List<Integer>> adj) {
    int[] colour = new int[adj.size()]; // 0 none, then 1 or -1
    for (int s = 0; s < adj.size(); s++) {
        if (colour[s] != 0) continue;
        colour[s] = 1;
        Queue<Integer> queue = new ArrayDeque<>(List.of(s));
        while (!queue.isEmpty()) {
            int u = queue.poll();
            for (int v : adj.get(u)) {
                if (colour[v] == colour[u]) return false;
                if (colour[v] == 0) {
                    colour[v] = -colour[u];
                    queue.add(v);
                }
            }
        }
    }
    return true;
}
```

All O(V + E).

## Common mistakes

- Using the undirected parent check on a directed graph, or a single `visited` array for directed cycles.
- Colouring only the first component.
- The parent check misses a cycle made of two parallel edges. Compare edge ids if they can occur.

Lab: [Lab03CyclesAndBipartite](../labs/src/main/java/com/graphs/labs/Lab03CyclesAndBipartite.java)
