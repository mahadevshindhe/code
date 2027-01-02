package com.trees.labs;

import java.util.Arrays;

/**
 * Every update copies only the O(log n) nodes on its path and shares the rest, so all old versions stay readable.
 * Version i counts the first i values of the array; subtracting two versions describes any range.
 */
public final class Lab22PersistentSegmentTree {

    private record Node(int count, Node left, Node right) {}

    private final int[] sorted;     // distinct values, ascending
    private final Node[] versions;  // versions[i] counts values[0..i-1] by position in sorted; null is an empty tree

    /** O(n log n) time and space. */
    public Lab22PersistentSegmentTree(int[] values) {
        throw new UnsupportedOperationException("TODO");
    }

    /** The k-th smallest value (k from 1) among positions from..to, both inclusive. Target: O(log n). */
    public int kthSmallest(int from, int to, int k) {
        throw new UnsupportedOperationException("TODO");
    }
}
