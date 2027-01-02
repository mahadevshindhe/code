package com.trees.labs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Heavy-light decomposition: lays the tree out in an array so that any path is O(log n) contiguous pieces and any
 * subtree is one piece. A range structure does the rest; this lab uses your Lab09FenwickTree, so solve that first.
 * Vertices are 0..n-1, rooted at 0.
 */
public final class Lab24HeavyLight {

    private final int[] parent;
    private final int[] depth;
    private final int[] size;     // vertices in the subtree
    private final int[] top;      // highest vertex of the heavy chain containing v
    private final int[] position; // index of v in the array
    private final long[] value;
    private final Lab09FenwickTree sums;

    public Lab24HeavyLight(int n, int[][] edges, long[] values) {
        List<List<Integer>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int[] e : edges) {
            adj.get(e[0]).add(e[1]);
            adj.get(e[1]).add(e[0]);
        }
        parent = new int[n];
        depth = new int[n];
        size = new int[n];
        top = new int[n];
        position = new int[n];
        value = values.clone();

        int[] order = new int[n]; // breadth-first: parents before children, without recursion
        parent[0] = -1;
        for (int head = 0, tail = 1; head < n; head++) {
            int v = order[head];
            for (int child : adj.get(v)) {
                if (child == parent[v]) continue;
                parent[child] = v;
                depth[child] = depth[v] + 1;
                order[tail++] = child;
            }
        }
        int[] heavy = new int[n]; // child with the largest subtree
        Arrays.fill(heavy, -1);
        for (int i = n - 1; i >= 0; i--) {
            int v = order[i];
            size[v]++;
            int p = parent[v];
            if (p < 0) continue;
            size[p] += size[v];
            if (heavy[p] < 0 || size[v] > size[heavy[p]]) heavy[p] = v;
        }
        long[] laidOut = new long[n];
        for (int v : order) { // v already has its position; give each child a block of its subtree's size
            laidOut[position[v]] = value[v];
            int next = position[v] + 1;
            if (heavy[v] >= 0) {
                top[heavy[v]] = top[v]; // the heavy child continues the chain
                position[heavy[v]] = next;
                next += size[heavy[v]];
            }
            for (int child : adj.get(v)) {
                if (child == parent[v] || child == heavy[v]) continue;
                top[child] = child;
                position[child] = next;
                next += size[child];
            }
        }
        sums = new Lab09FenwickTree(laidOut);
    }

    /** O(log n). */
    public void set(int v, long newValue) {
        sums.add(position[v], newValue - value[v]);
        value[v] = newValue;
    }

    /** Sum of the values on the path from a to b, both included. O(log^2 n). */
    public long pathSum(int a, int b) {
        long sum = 0;
        while (top[a] != top[b]) {
            if (depth[top[a]] < depth[top[b]]) { // always climb from the chain that starts lower
                int swap = a;
                a = b;
                b = swap;
            }
            sum += sums.rangeSum(position[top[a]], position[a]);
            a = parent[top[a]];
        }
        return sum + sums.rangeSum(Math.min(position[a], position[b]), Math.max(position[a], position[b]));
    }

    /** Sum of the values in the subtree of v. O(log n). */
    public long subtreeSum(int v) {
        return sums.rangeSum(position[v], position[v] + size[v] - 1);
    }
}
