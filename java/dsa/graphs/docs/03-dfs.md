# Depth-first search

Follows one path as far as it goes, then backs up. It is the base for cycle detection, topological sort, bridges and SCCs.

**Use it when** you need to visit everything reachable, count or label components, or compute something from a vertex's descendants.

```
    0
   / \        visit order: 0 1 3 2
  1   2       finish order: 3 1 2 0
  |
  3
```

## Template

```java
static int countComponents(List<List<Integer>> adj) {
    boolean[] visited = new boolean[adj.size()];
    int count = 0;
    for (int u = 0; u < adj.size(); u++) {
        if (!visited[u]) {
            count++;
            dfs(adj, u, visited);
        }
    }
    return count;
}

static void dfs(List<List<Integer>> adj, int u, boolean[] visited) {
    visited[u] = true;
    // work here runs before the descendants (preorder)
    for (int v : adj.get(u)) {
        if (!visited[v]) dfs(adj, v, visited);
    }
    // work here runs after the descendants (postorder)
}
```

Time O(V + E), space O(V) for the call stack.

## BFS or DFS?

| Need | Choose |
|---|---|
| Fewest steps | BFS |
| Reachability, components | Either |
| Cycles in a directed graph, finish order, low-link | DFS |
| Very deep graph | BFS, or DFS with your own stack |

## Common mistakes

- Starting from vertex 0 only. The graph may be disconnected.
- `StackOverflowError` on long chains, often somewhere above 10,000 levels. Use an explicit stack.
- Unmarking `visited` on the way back. Do that only when enumerating all paths, which is exponential.

Lab: [Lab02Traversal](../labs/src/main/java/com/graphs/labs/Lab02Traversal.java)
