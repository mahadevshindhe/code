package com.trees.labs;

import java.util.ArrayList;
import java.util.List;

/** Dynamic programming on trees, including rerooting: answers for every possible root in O(n) instead of O(n^2). */
public final class Lab26TreeDp {

    private Lab26TreeDp() {}

    /** Largest total weight of vertices of which no two are neighbours. Weights may be negative; empty is allowed. */
    public static long maxIndependentSet(int[][] edges, long[] weights) {
        throw new UnsupportedOperationException("TODO");
    }

    /** For every vertex, the sum of its distances in edges to all others. Target: O(n). */
    public static long[] sumOfDistances(int n, int[][] edges) {
        throw new UnsupportedOperationException("TODO");
    }

    /** For every vertex, the distance to the vertex furthest from it: the tree height if rooted there. Target: O(n). */
    public static int[] heightFromEveryRoot(int n, int[][] edges) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: the tree rooted at 0. Read order backwards for children first, forwards for parents first. */
    private static final class Rooted {
        final int[] parent;
        final int[] order;

        Rooted(int n, int[][] edges) {
            List<List<Integer>> adj = new ArrayList<>();
            for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
            for (int[] e : edges) {
                adj.get(e[0]).add(e[1]);
                adj.get(e[1]).add(e[0]);
            }
            parent = new int[n];
            parent[0] = -1;
            order = new int[n];
            for (int head = 0, tail = 1; head < n; head++) {
                for (int child : adj.get(order[head])) {
                    if (child == parent[order[head]]) continue;
                    parent[child] = order[head];
                    order[tail++] = child;
                }
            }
        }
    }
}
