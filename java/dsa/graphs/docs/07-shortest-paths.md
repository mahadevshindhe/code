# Weighted shortest paths

## Choose the algorithm

| Situation | Algorithm | Time |
|---|---|---|
| All edges cost the same | [BFS](02-bfs.md) | O(V + E) |
| Weights are only 0 or 1 | 0-1 BFS | O(V + E) |
| Non-negative weights, one source | Dijkstra | O((V + E) log V) |
| Negative weights, or a limit on edges | Bellman-Ford | O(V · E) |
| All pairs, up to a few hundred vertices | Floyd-Warshall | O(V³) |
| DAG | Relax in [topological order](05-topological-sort.md) | O(V + E) |

They all repeat one step, called **relaxation**: if going through `u` makes `v` cheaper, update `v`.

```
0 --10--> 1        dist[1] = 10 at first
|         ^        then dist[2] = 1
+-1-> 2 --2        and 1 + 2 = 3 beats 10
```

## Dijkstra

```java
static long[] dijkstra(List<List<int[]>> adj, int source) { // neighbour = {to, weight}
    long[] dist = new long[adj.size()];
    Arrays.fill(dist, Long.MAX_VALUE);
    dist[source] = 0;
    PriorityQueue<long[]> heap = new PriorityQueue<>(Comparator.comparingLong(a -> a[1]));
    heap.add(new long[] {source, 0});
    while (!heap.isEmpty()) {
        long[] top = heap.poll();
        int u = (int) top[0];
        if (top[1] > dist[u]) continue; // stale entry
        for (int[] e : adj.get(u)) {
            long candidate = dist[u] + e[1];
            if (candidate < dist[e[0]]) {
                dist[e[0]] = candidate;
                heap.add(new long[] {e[0], candidate});
            }
        }
    }
    return dist;
}
```

It assumes a settled vertex can never get cheaper, so negative weights break it. The path cost does not have to be a sum: a maximum works too.

## Bellman-Ford with an edge limit

```java
static long[] atMostEdges(int n, int[][] edges, int source, int maxEdges) {
    long[] dist = new long[n];
    Arrays.fill(dist, Long.MAX_VALUE);
    dist[source] = 0;
    for (int pass = 0; pass < maxEdges; pass++) {
        long[] next = dist.clone(); // read the old pass, write the new one
        for (int[] e : edges) {
            if (dist[e[0]] != Long.MAX_VALUE) {
                next[e[1]] = Math.min(next[e[1]], dist[e[0]] + e[2]);
            }
        }
        dist = next;
    }
    return dist;
}
```

`V - 1` passes give the true shortest paths. If one more pass still improves something, there is a negative cycle.

## 0-1 BFS

Use a deque. Relaxing a 0 edge adds the vertex to the front; a 1 edge adds it to the back.

## Floyd-Warshall

```java
static void allPairs(long[][] dist) { // use a large value such as 1L << 60 for "no path"
    int n = dist.length;
    for (int via = 0; via < n; via++)
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++)
                dist[i][j] = Math.min(dist[i][j], dist[i][via] + dist[via][j]);
}
```

## Common mistakes

- Overflow from adding to `MAX_VALUE`. Check for it, or use a smaller "infinity".
- Forgetting the stale-entry check in Dijkstra, which makes it slow.
- Making `via` an inner loop in Floyd-Warshall.
- Using plain Dijkstra when stops are limited. The state must then include the stops used.

Lab: [Lab06ShortestPaths](../labs/src/main/java/com/graphs/labs/Lab06ShortestPaths.java)
