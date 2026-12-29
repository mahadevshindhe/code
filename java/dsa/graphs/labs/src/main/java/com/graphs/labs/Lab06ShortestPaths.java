package com.graphs.labs;

import com.graphs.labs.Lab01Representations.Edge;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/** Weighted shortest paths. Unreachable vertices have distance INF. */
public final class Lab06ShortestPaths {

    public static final long INF = Long.MAX_VALUE;

    private record Entry(int vertex, long distance) {}

    private Lab06ShortestPaths() {}

    /** O((V + E) log V). Requires non-negative weights. */
    public static long[] dijkstra(List<List<Edge>> adj, int source) {
        long[] dist = new long[adj.size()];
        Arrays.fill(dist, INF);
        dist[source] = 0;
        PriorityQueue<Entry> heap = new PriorityQueue<>(Comparator.comparingLong(Entry::distance));
        heap.add(new Entry(source, 0));
        while (!heap.isEmpty()) {
            Entry current = heap.poll();
            int u = current.vertex();
            if (current.distance() > dist[u]) continue; // stale: a shorter path was found later
            for (Edge e : adj.get(u)) {
                if (e.weight() < 0) throw new IllegalArgumentException("Dijkstra needs non-negative weights");
                long candidate = dist[u] + e.weight();
                if (candidate < dist[e.to()]) {
                    dist[e.to()] = candidate;
                    heap.add(new Entry(e.to(), candidate));
                }
            }
        }
        return dist;
    }

    /** O(V * E). Allows negative weights. Empty if a negative cycle is reachable from source. */
    public static Optional<long[]> bellmanFord(int n, int[][] edges, int source) {
        long[] dist = new long[n];
        Arrays.fill(dist, INF);
        dist[source] = 0;
        for (int pass = 1; pass <= n; pass++) {
            boolean changed = false;
            for (int[] e : edges) {
                if (dist[e[0]] != INF && dist[e[0]] + e[2] < dist[e[1]]) {
                    dist[e[1]] = dist[e[0]] + e[2];
                    changed = true;
                }
            }
            if (!changed) return Optional.of(dist);
        }
        // A shortest path has at most n-1 edges, so a change in pass n means a negative cycle.
        return Optional.empty();
    }

    /** All pairs, O(V^3). Allows negative edges but not negative cycles. */
    public static long[][] floydWarshall(int n, int[][] edges) {
        long[][] dist = new long[n][n];
        for (int i = 0; i < n; i++) {
            Arrays.fill(dist[i], INF);
            dist[i][i] = 0;
        }
        for (int[] e : edges) dist[e[0]][e[1]] = Math.min(dist[e[0]][e[1]], e[2]);
        for (int via = 0; via < n; via++) { // "via" must be the outermost loop
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    if (dist[i][via] != INF && dist[via][j] != INF) {
                        dist[i][j] = Math.min(dist[i][j], dist[i][via] + dist[via][j]);
                    }
                }
            }
        }
        return dist;
    }

    /** O(V + E) when every weight is 0 or 1: a deque replaces the heap. */
    public static long[] zeroOneBfs(List<List<Edge>> adj, int source) {
        long[] dist = new long[adj.size()];
        Arrays.fill(dist, INF);
        dist[source] = 0;
        Deque<Integer> deque = new ArrayDeque<>();
        deque.add(source);
        while (!deque.isEmpty()) {
            int u = deque.pollFirst();
            for (Edge e : adj.get(u)) {
                if (e.weight() != 0 && e.weight() != 1) throw new IllegalArgumentException("weights must be 0 or 1");
                if (dist[u] + e.weight() < dist[e.to()]) {
                    dist[e.to()] = dist[u] + e.weight();
                    if (e.weight() == 0) deque.addFirst(e.to());
                    else deque.addLast(e.to());
                }
            }
        }
        return dist;
    }
}
