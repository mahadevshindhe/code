package com.graphs.labs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Queue;

/** Order vertices so every edge points forward. O(V + E). Empty result means the graph has a cycle. */
public final class Lab04TopologicalSort {

    private Lab04TopologicalSort() {}

    /** Kahn's algorithm: repeatedly remove a vertex with no remaining prerequisites. */
    public static Optional<List<Integer>> kahn(List<List<Integer>> adj) {
        int[] inDegree = Lab01Representations.inDegrees(adj);
        Queue<Integer> ready = new ArrayDeque<>();
        for (int u = 0; u < adj.size(); u++) {
            if (inDegree[u] == 0) ready.add(u);
        }
        List<Integer> order = new ArrayList<>();
        while (!ready.isEmpty()) {
            int u = ready.poll();
            order.add(u);
            for (int v : adj.get(u)) {
                if (--inDegree[v] == 0) ready.add(v);
            }
        }
        // Vertices on a cycle never reach in-degree 0.
        return order.size() == adj.size() ? Optional.of(order) : Optional.empty();
    }

    /** A vertex finishes after everything it points to, so reversed finish order is topological. */
    public static Optional<List<Integer>> dfs(List<List<Integer>> adj) {
        if (Lab03CyclesAndBipartite.hasCycleDirected(adj)) return Optional.empty();
        boolean[] visited = new boolean[adj.size()];
        List<Integer> finished = new ArrayList<>();
        for (int u = 0; u < adj.size(); u++) {
            if (!visited[u]) visit(adj, u, visited, finished);
        }
        Collections.reverse(finished);
        return Optional.of(finished);
    }

    private static void visit(List<List<Integer>> adj, int u, boolean[] visited, List<Integer> finished) {
        visited[u] = true;
        for (int v : adj.get(u)) {
            if (!visited[v]) visit(adj, v, visited, finished);
        }
        finished.add(u);
    }
}
