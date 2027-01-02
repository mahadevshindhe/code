package com.trees.labs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/** Ancestor queries on a fixed tree with vertices 0..n-1, rooted at 0. O(n log n) to build, O(log n) per query. */
public final class Lab23BinaryLifting {

    private final int[] depth;
    private final int[][] up; // up[k][v] is the 2^k-th ancestor of v; the root is its own ancestor

    /** edges are {a, b} pairs forming a tree. */
    public Lab23BinaryLifting(int n, int[][] edges) {
        List<List<Integer>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int[] e : edges) {
            adj.get(e[0]).add(e[1]);
            adj.get(e[1]).add(e[0]);
        }
        depth = new int[n];
        up = new int[32 - Integer.numberOfLeadingZeros(n)][n];
        Queue<Integer> queue = new ArrayDeque<>();
        queue.add(0);
        while (!queue.isEmpty()) {
            int v = queue.remove();
            for (int k = 1; k < up.length; k++) up[k][v] = up[k - 1][up[k - 1][v]]; // ancestors are already done
            for (int child : adj.get(v)) {
                if (child == up[0][v]) continue;
                up[0][child] = v;
                depth[child] = depth[v] + 1;
                queue.add(child);
            }
        }
    }

    /** The ancestor steps levels above v, or -1 if that is above the root. */
    public int ancestor(int v, int steps) {
        if (steps > depth[v]) return -1;
        for (int k = 0; k < up.length; k++) {
            if ((steps >> k & 1) == 1) v = up[k][v];
        }
        return v;
    }

    /** Lowest common ancestor. */
    public int lca(int a, int b) {
        if (depth[a] < depth[b]) return lca(b, a);
        a = ancestor(a, depth[a] - depth[b]);
        if (a == b) return a;
        for (int k = up.length - 1; k >= 0; k--) { // jump while the ancestors still differ
            if (up[k][a] != up[k][b]) {
                a = up[k][a];
                b = up[k][b];
            }
        }
        return up[0][a];
    }

    /** Number of edges between a and b. */
    public int distance(int a, int b) {
        return depth[a] + depth[b] - 2 * depth[lca(a, b)];
    }
}
