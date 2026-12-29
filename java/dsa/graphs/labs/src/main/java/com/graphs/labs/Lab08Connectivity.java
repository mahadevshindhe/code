package com.graphs.labs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tarjan's low-link algorithms, all O(V + E).
 * low[u] is the earliest discovery time reachable from u's DFS subtree using at most one back edge.
 */
public final class Lab08Connectivity {

    private Lab08Connectivity() {}

    /** Strongly connected components of a directed graph, sinks first (reverse topological order). */
    public static List<List<Integer>> stronglyConnectedComponents(List<List<Integer>> adj) {
        return new SccSearch(adj).run();
    }

    /** Edges of an undirected graph whose removal disconnects something, as indices into edges. */
    public static List<Integer> bridges(int n, int[][] edges) {
        CutSearch search = new CutSearch(n, edges);
        search.run();
        return search.bridges.stream().sorted().toList();
    }

    /** Vertices of an undirected graph whose removal disconnects something, ascending. */
    public static Set<Integer> articulationPoints(int n, int[][] edges) {
        CutSearch search = new CutSearch(n, edges);
        search.run();
        return search.articulationPoints;
    }

    private static final class SccSearch {
        private final List<List<Integer>> adj;
        private final int[] discovered; // 0 means unseen
        private final int[] low;
        private final boolean[] onStack;
        private final Deque<Integer> stack = new ArrayDeque<>();
        private final List<List<Integer>> components = new ArrayList<>();
        private int time;

        SccSearch(List<List<Integer>> adj) {
            this.adj = adj;
            discovered = new int[adj.size()];
            low = new int[adj.size()];
            onStack = new boolean[adj.size()];
        }

        List<List<Integer>> run() {
            for (int u = 0; u < adj.size(); u++) {
                if (discovered[u] == 0) dfs(u);
            }
            return components;
        }

        private void dfs(int u) {
            discovered[u] = low[u] = ++time;
            stack.push(u);
            onStack[u] = true;
            for (int v : adj.get(u)) {
                if (discovered[v] == 0) {
                    dfs(v);
                    low[u] = Math.min(low[u], low[v]);
                } else if (onStack[v]) { // off-stack vertices belong to a finished component
                    low[u] = Math.min(low[u], discovered[v]);
                }
            }
            if (low[u] == discovered[u]) { // u is the root of its component
                List<Integer> component = new ArrayList<>();
                int v;
                do {
                    v = stack.pop();
                    onStack[v] = false;
                    component.add(v);
                } while (v != u);
                components.add(component);
            }
        }
    }

    private static final class CutSearch {
        private final int[][] edges;
        private final List<List<Integer>> incident = new ArrayList<>(); // edge indices per vertex
        private final int[] discovered; // 0 means unseen
        private final int[] low;
        private final List<Integer> bridges = new ArrayList<>();
        private final Set<Integer> articulationPoints = new TreeSet<>();
        private int time;

        CutSearch(int n, int[][] edges) {
            this.edges = edges;
            discovered = new int[n];
            low = new int[n];
            for (int i = 0; i < n; i++) incident.add(new ArrayList<>());
            for (int i = 0; i < edges.length; i++) {
                incident.get(edges[i][0]).add(i);
                incident.get(edges[i][1]).add(i);
            }
        }

        void run() {
            for (int u = 0; u < discovered.length; u++) {
                if (discovered[u] == 0) dfs(u, -1);
            }
        }

        private void dfs(int u, int parentEdge) {
            discovered[u] = low[u] = ++time;
            int children = 0;
            for (int id : incident.get(u)) {
                if (id == parentEdge) continue; // compare edges, not vertices, so parallel edges count
                int v = edges[id][0] == u ? edges[id][1] : edges[id][0];
                if (discovered[v] != 0) {
                    low[u] = Math.min(low[u], discovered[v]);
                    continue;
                }
                children++;
                dfs(v, id);
                low[u] = Math.min(low[u], low[v]);
                if (low[v] > discovered[u]) bridges.add(id);
                if (parentEdge != -1 && low[v] >= discovered[u]) articulationPoints.add(u);
            }
            if (parentEdge == -1 && children > 1) articulationPoints.add(u);
        }
    }
}
