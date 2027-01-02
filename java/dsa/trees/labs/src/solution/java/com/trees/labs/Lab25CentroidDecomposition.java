package com.trees.labs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * Divide and conquer on a tree. Removing a centroid leaves parts of at most half the size, so there are O(log n)
 * rounds. In each round, handle the paths through the centroid and leave the rest to the parts.
 */
public final class Lab25CentroidDecomposition {

    private record Edge(int to, int weight) {}

    /** A vertex in the part being processed; parentIndex refers to the same breadth-first list. */
    private record Visit(int vertex, int parentIndex, long distance) {}

    private final List<List<Edge>> adj = new ArrayList<>();
    private final boolean[] removed;

    private Lab25CentroidDecomposition(int n, int[][] edges) {
        removed = new boolean[n];
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int[] e : edges) {
            adj.get(e[0]).add(new Edge(e[1], e[2]));
            adj.get(e[1]).add(new Edge(e[0], e[2]));
        }
    }

    /**
     * Number of vertex pairs at distance at most limit. edges are {a, b, weight}, weight >= 0, and form a tree.
     * Target: O(n log^2 n). Checking every pair is O(n^2).
     */
    public static long pairsWithin(int n, int[][] edges, long limit) {
        return new Lab25CentroidDecomposition(n, edges).solve(limit);
    }

    private long solve(long limit) {
        long pairs = 0;
        Deque<Integer> parts = new ArrayDeque<>();
        parts.push(0);
        while (!parts.isEmpty()) {
            int centroid = centroid(parts.pop());
            pairs += countPairs(visit(centroid, 0), limit);
            removed[centroid] = true;
            for (Edge e : adj.get(centroid)) {
                if (removed[e.to]) continue;
                // Two vertices in the same part do not meet at the centroid, so take those pairs back out.
                pairs -= countPairs(visit(e.to, e.weight), limit);
                parts.push(e.to);
            }
        }
        return pairs;
    }

    /** Breadth-first, so a long chain cannot overflow the stack. */
    private List<Visit> visit(int start, long distance) {
        List<Visit> visits = new ArrayList<>();
        visits.add(new Visit(start, -1, distance));
        for (int i = 0; i < visits.size(); i++) {
            Visit v = visits.get(i);
            int parent = v.parentIndex < 0 ? -1 : visits.get(v.parentIndex).vertex;
            for (Edge e : adj.get(v.vertex)) {
                if (e.to != parent && !removed[e.to]) visits.add(new Visit(e.to, i, v.distance + e.weight));
            }
        }
        return visits;
    }

    private int centroid(int start) {
        List<Visit> visits = visit(start, 0);
        int total = visits.size();
        int[] size = new int[total];
        for (int i = total - 1; i >= 0; i--) { // children first
            size[i]++;
            if (2 * size[i] >= total) return visits.get(i).vertex; // first subtree with half: all its parts are smaller
            size[visits.get(i).parentIndex] += size[i];
        }
        throw new AssertionError("the whole part always has at least half the vertices");
    }

    private static long countPairs(List<Visit> visits, long limit) {
        long[] distances = visits.stream().mapToLong(Visit::distance).toArray();
        Arrays.sort(distances);
        long pairs = 0;
        int low = 0;
        int high = distances.length - 1;
        while (low < high) {
            if (distances[low] + distances[high] <= limit) pairs += high - low++; // low pairs with everything up to high
            else high--;
        }
        return pairs;
    }
}
