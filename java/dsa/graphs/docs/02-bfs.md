# Breadth-first search

Explores in rings: everything 1 step away, then 2 steps, and so on. The first time BFS reaches a vertex, it has used the fewest edges.

**Use it when** you need the fewest steps and every step costs the same, or when something spreads outward in rounds.

```
level 0:      0
             / \
level 1:    1   2        queue: 0 | 1 2 | 3 4
           /     \
level 2:  3       4
```

## Template

```java
static int[] distances(List<List<Integer>> adj, int source) {
    int[] dist = new int[adj.size()];
    Arrays.fill(dist, -1); // -1 also means "not visited"
    Queue<Integer> queue = new ArrayDeque<>();
    dist[source] = 0;
    queue.add(source);
    while (!queue.isEmpty()) {
        int u = queue.poll();
        for (int v : adj.get(u)) {
            if (dist[v] == -1) {
                dist[v] = dist[u] + 1;
                queue.add(v);
            }
        }
    }
    return dist;
}
```

Time O(V + E), space O(V).

## Variations

- **Multi-source:** put every source in the queue at distance 0. Gives the distance to the nearest source in one pass.
- **Level by level:** loop `for (int k = queue.size(); k > 0; k--)` inside the `while` to process one round at a time.
- **Recover the path:** store `parent[v] = u`, then walk back from the target.
- **Bidirectional:** search from both ends when the branching is large and the target is known.

## Common mistakes

- Marking a vertex when it leaves the queue. Mark it when it enters, or it is queued many times.
- Using BFS on weighted edges. Use [Dijkstra](07-shortest-paths.md).
- Counting vertices when the question asks for moves, or the reverse.

Lab: [Lab02Traversal](../labs/src/main/java/com/graphs/labs/Lab02Traversal.java)
