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
        throw new UnsupportedOperationException("TODO");
    }
}
