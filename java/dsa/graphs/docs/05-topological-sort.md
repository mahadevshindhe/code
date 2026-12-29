# Topological sort

Orders the vertices of a directed graph so that every edge points forward. An order exists only if the graph has no cycle.

**Use it when** you see prerequisites, dependencies, build order or "must come before".

```
shirt --> tie --> jacket        one valid order:
trousers --> shoes              shirt, trousers, tie, shoes, jacket
trousers --> jacket
```

## Template: Kahn's algorithm

```java
static List<Integer> topologicalOrder(List<List<Integer>> adj) {
    int n = adj.size();
    int[] inDegree = new int[n];
    for (List<Integer> next : adj) for (int v : next) inDegree[v]++;
    Queue<Integer> ready = new ArrayDeque<>();
    for (int u = 0; u < n; u++) if (inDegree[u] == 0) ready.add(u);

    List<Integer> order = new ArrayList<>();
    while (!ready.isEmpty()) {
        int u = ready.poll();
        order.add(u);
        for (int v : adj.get(u)) {
            if (--inDegree[v] == 0) ready.add(v);
        }
    }
    return order; // shorter than n means there is a cycle
}
```

Time O(V + E). The alternative is DFS: reverse the finish order.

## Variations

- **Fewest rounds or semesters:** process the queue level by level.
- **Smallest order alphabetically or numerically:** use a `PriorityQueue`.
- **Longest or shortest path in a DAG:** relax edges in topological order, O(V + E), even with negative weights.
- **Unique order:** the queue never holds more than one vertex.

## Common mistakes

- Reversing edges. `[a, b]` meaning "b before a" is the edge `b -> a`.
- Not checking the order's length, so a cycle goes unnoticed.
- Comparing against one exact answer when several orders are valid.

Lab: [Lab04TopologicalSort](../labs/src/main/java/com/graphs/labs/Lab04TopologicalSort.java)
