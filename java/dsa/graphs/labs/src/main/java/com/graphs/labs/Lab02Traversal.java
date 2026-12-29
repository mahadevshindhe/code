package com.graphs.labs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Queue;

/** BFS and DFS. Every method is O(V + E). */
public final class Lab02Traversal {

    private Lab02Traversal() {}

    public static List<Integer> bfs(List<List<Integer>> adj, int start) {
        List<Integer> order = new ArrayList<>();
        boolean[] visited = new boolean[adj.size()];
        Queue<Integer> queue = new ArrayDeque<>();
        visited[start] = true;
        queue.add(start);
        while (!queue.isEmpty()) {
            int u = queue.poll();
            order.add(u);
            for (int v : adj.get(u)) {
                if (!visited[v]) {
                    visited[v] = true; // mark on enqueue, or v can be queued many times
                    queue.add(v);
                }
            }
        }
        return order;
    }

    public static List<Integer> dfsRecursive(List<List<Integer>> adj, int start) {
        List<Integer> order = new ArrayList<>();
        dfs(adj, start, new boolean[adj.size()], order);
        return order;
    }

    private static void dfs(List<List<Integer>> adj, int u, boolean[] visited, List<Integer> order) {
        visited[u] = true;
        order.add(u);
        for (int v : adj.get(u)) {
            if (!visited[v]) dfs(adj, v, visited, order);
        }
    }

    /** Same order as the recursive version, without the risk of StackOverflowError. */
    public static List<Integer> dfsIterative(List<List<Integer>> adj, int start) {
        List<Integer> order = new ArrayList<>();
        boolean[] visited = new boolean[adj.size()];
        Deque<Integer> stack = new ArrayDeque<>();
        stack.push(start);
        while (!stack.isEmpty()) {
            int u = stack.pop();
            if (visited[u]) continue;
            visited[u] = true; // mark on pop: a vertex may be pushed more than once
            order.add(u);
            List<Integer> neighbours = adj.get(u);
            for (int i = neighbours.size() - 1; i >= 0; i--) { // reversed so the first neighbour pops first
                if (!visited[neighbours.get(i)]) stack.push(neighbours.get(i));
            }
        }
        return order;
    }

    /** Fewest-edges path from source to target, or an empty list if unreachable. */
    public static List<Integer> shortestPath(List<List<Integer>> adj, int source, int target) {
        int[] parent = new int[adj.size()];
        Arrays.fill(parent, -1);
        parent[source] = source;
        Queue<Integer> queue = new ArrayDeque<>();
        queue.add(source);
        while (!queue.isEmpty() && parent[target] == -1) {
            int u = queue.poll();
            for (int v : adj.get(u)) {
                if (parent[v] == -1) {
                    parent[v] = u;
                    queue.add(v);
                }
            }
        }
        if (parent[target] == -1) return List.of();

        List<Integer> path = new ArrayList<>();
        for (int v = target; v != source; v = parent[v]) path.add(v);
        path.add(source);
        Collections.reverse(path);
        return path;
    }

    /** Connected components of an undirected graph. */
    public static int countComponents(List<List<Integer>> adj) {
        boolean[] visited = new boolean[adj.size()];
        int count = 0;
        for (int u = 0; u < adj.size(); u++) {
            if (!visited[u]) {
                count++;
                dfs(adj, u, visited, new ArrayList<>());
            }
        }
        return count;
    }
}
