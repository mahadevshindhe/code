package com.graphs.labs;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Queue;

/** Cycle detection and two-colouring. Every method is O(V + E). */
public final class Lab03CyclesAndBipartite {

    private enum State { UNSEEN, IN_PROGRESS, DONE }

    private Lab03CyclesAndBipartite() {}

    /** Undirected, no parallel edges: a visited neighbour that is not our parent closes a cycle. */
    public static boolean hasCycleUndirected(List<List<Integer>> adj) {
        boolean[] visited = new boolean[adj.size()];
        for (int u = 0; u < adj.size(); u++) {
            if (!visited[u] && undirectedDfs(adj, u, -1, visited)) return true;
        }
        return false;
    }

    private static boolean undirectedDfs(List<List<Integer>> adj, int u, int parent, boolean[] visited) {
        visited[u] = true;
        for (int v : adj.get(u)) {
            if (v == parent) continue;
            if (visited[v] || undirectedDfs(adj, v, u, visited)) return true;
        }
        return false;
    }

    /** Directed: only an edge to a vertex still on the recursion stack closes a cycle. */
    public static boolean hasCycleDirected(List<List<Integer>> adj) {
        State[] state = new State[adj.size()];
        Arrays.fill(state, State.UNSEEN);
        for (int u = 0; u < adj.size(); u++) {
            if (state[u] == State.UNSEEN && directedDfs(adj, u, state)) return true;
        }
        return false;
    }

    private static boolean directedDfs(List<List<Integer>> adj, int u, State[] state) {
        state[u] = State.IN_PROGRESS;
        for (int v : adj.get(u)) {
            if (state[v] == State.IN_PROGRESS) return true;
            if (state[v] == State.UNSEEN && directedDfs(adj, v, state)) return true;
        }
        state[u] = State.DONE;
        return false;
    }

    /** Colours (0 or 1) such that no edge joins equal colours, or empty if an odd cycle exists. */
    public static Optional<int[]> twoColour(List<List<Integer>> adj) {
        int[] colour = new int[adj.size()];
        Arrays.fill(colour, -1);
        for (int start = 0; start < adj.size(); start++) {
            if (colour[start] != -1) continue;
            colour[start] = 0;
            Queue<Integer> queue = new ArrayDeque<>();
            queue.add(start);
            while (!queue.isEmpty()) {
                int u = queue.poll();
                for (int v : adj.get(u)) {
                    if (colour[v] == colour[u]) return Optional.empty();
                    if (colour[v] == -1) {
                        colour[v] = 1 - colour[u];
                        queue.add(v);
                    }
                }
            }
        }
        return Optional.of(colour);
    }
}
