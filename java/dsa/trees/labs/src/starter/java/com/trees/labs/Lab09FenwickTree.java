package com.trees.labs;

/** Binary indexed tree: prefix sums with updates, in one array of n + 1 longs. Positions are 0-based. */
public final class Lab09FenwickTree {

    private final long[] tree; // tree[i] covers the (i & -i) positions ending at i, counting from 1

    /** Target: O(n), not O(n log n). */
    public Lab09FenwickTree(long[] values) {
        throw new UnsupportedOperationException("TODO");
    }

    /** O(log n). */
    public void add(int index, long delta) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Sum of positions 0..index. An index of -1 gives 0. O(log n). */
    public long prefixSum(int index) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Sum of positions from..to, both inclusive. */
    public long rangeSum(int from, int to) {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Smallest index whose prefix sum is at least target, or the array length if there is none.
     * Requires non-negative values and target > 0. Target: O(log n) in one descent, without binary search on prefixSum.
     */
    public int lowerBound(long target) {
        throw new UnsupportedOperationException("TODO");
    }
}
