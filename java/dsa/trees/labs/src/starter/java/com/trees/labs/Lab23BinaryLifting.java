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
        throw new UnsupportedOperationException("TODO");
    }

    /** The ancestor steps levels above v, or -1 if that is above the root. */
    public int ancestor(int v, int steps) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Lowest common ancestor. */
    public int lca(int a, int b) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Number of edges between a and b. */
    public int distance(int a, int b) {
        throw new UnsupportedOperationException("TODO");
    }
}
