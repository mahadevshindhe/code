package com.trees.labs;

import java.util.ArrayList;
import java.util.List;

/** Dynamic programming on trees, including rerooting: answers for every possible root in O(n) instead of O(n^2). */
public final class Lab26TreeDp {

    private Lab26TreeDp() {}

    /** Largest total weight of vertices of which no two are neighbours. Weights may be negative; empty is allowed. */
    public static long maxIndependentSet(int[][] edges, long[] weights) {
        Rooted tree = new Rooted(weights.length, edges);
        long[] taken = weights.clone();
        long[] skipped = new long[weights.length];
        for (int i = weights.length - 1; i > 0; i--) { // children before parents; 0 is the root
            int v = tree.order[i];
            int p = tree.parent[v];
            taken[p] += skipped[v];
            skipped[p] += Math.max(taken[v], skipped[v]);
        }
        return Math.max(taken[0], skipped[0]);
    }

    /** For every vertex, the sum of its distances in edges to all others. Target: O(n). */
    public static long[] sumOfDistances(int n, int[][] edges) {
        Rooted tree = new Rooted(n, edges);
        int[] size = new int[n];
        long[] sum = new long[n];
        for (int i = n - 1; i >= 0; i--) { // up: answer for the root only
            int v = tree.order[i];
            size[v]++;
            if (i == 0) break;
            size[tree.parent[v]] += size[v];
            sum[tree.parent[v]] += sum[v] + size[v];
        }
        for (int i = 1; i < n; i++) { // down: moving the root to v brings size[v] closer and the others further away
            int v = tree.order[i];
            sum[v] = sum[tree.parent[v]] + n - 2L * size[v];
        }
        return sum;
    }

    /** For every vertex, the distance to the vertex furthest from it: the tree height if rooted there. Target: O(n). */
    public static int[] heightFromEveryRoot(int n, int[][] edges) {
        Rooted tree = new Rooted(n, edges);
        int[] longest = new int[n]; // two longest downward paths through different children
        int[] second = new int[n];
        for (int i = n - 1; i > 0; i--) offer(longest, second, tree.parent[tree.order[i]], longest[tree.order[i]] + 1);
        for (int i = 1; i < n; i++) {
            int v = tree.order[i];
            int p = tree.parent[v];
            // If p's longest path runs through v itself, v has to use p's second best.
            int throughParent = longest[p] == longest[v] + 1 ? second[p] : longest[p];
            offer(longest, second, v, throughParent + 1);
        }
        return longest;
    }

    private static void offer(int[] longest, int[] second, int v, int candidate) {
        if (candidate > longest[v]) {
            second[v] = longest[v];
            longest[v] = candidate;
        } else {
            second[v] = Math.max(second[v], candidate);
        }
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
