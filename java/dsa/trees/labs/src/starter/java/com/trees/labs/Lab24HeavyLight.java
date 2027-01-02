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
        throw new UnsupportedOperationException("TODO");
    }

    /** O(log n). */
    public void set(int v, long newValue) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Sum of the values on the path from a to b, both included. O(log^2 n). */
    public long pathSum(int a, int b) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Sum of the values in the subtree of v. O(log n). */
    public long subtreeSum(int v) {
        throw new UnsupportedOperationException("TODO");
    }
}
