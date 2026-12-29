package com.graphs.labs;

import java.util.ArrayList;
import java.util.List;

/** Ways to store a graph whose vertices are numbered 0..n-1. */
public final class Lab01Representations {

    /** A weighted edge as seen from its source vertex. */
    public record Edge(int to, int weight) {}

    private Lab01Representations() {}

    /** Space O(V + E). The default choice for most problems. */
    public static List<List<Integer>> adjacencyList(int n, int[][] edges, boolean directed) {
        List<List<Integer>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int[] e : edges) {
            adj.get(e[0]).add(e[1]);
            if (!directed) adj.get(e[1]).add(e[0]);
        }
        return adj;
    }

    /** Space O(V^2), but edge lookup is O(1). Good for small or dense graphs. */
    public static boolean[][] adjacencyMatrix(int n, int[][] edges, boolean directed) {
        boolean[][] matrix = new boolean[n][n];
        for (int[] e : edges) {
            matrix[e[0]][e[1]] = true;
            if (!directed) matrix[e[1]][e[0]] = true;
        }
        return matrix;
    }

    /** Each input edge is {from, to, weight}. */
    public static List<List<Edge>> weightedAdjacencyList(int n, int[][] edges, boolean directed) {
        List<List<Edge>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int[] e : edges) {
            adj.get(e[0]).add(new Edge(e[1], e[2]));
            if (!directed) adj.get(e[1]).add(new Edge(e[0], e[2]));
        }
        return adj;
    }

    /** Number of incoming edges per vertex of a directed graph. */
    public static int[] inDegrees(List<List<Integer>> adj) {
        int[] degree = new int[adj.size()];
        for (List<Integer> neighbours : adj) {
            for (int v : neighbours) degree[v]++;
        }
        return degree;
    }
}
