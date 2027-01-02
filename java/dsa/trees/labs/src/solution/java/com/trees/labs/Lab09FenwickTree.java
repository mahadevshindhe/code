package com.trees.labs;

/** Binary indexed tree: prefix sums with updates, in one array of n + 1 longs. Positions are 0-based. */
public final class Lab09FenwickTree {

    private final long[] tree; // tree[i] covers the (i & -i) positions ending at i, counting from 1

    /** Target: O(n), not O(n log n). */
    public Lab09FenwickTree(long[] values) {
        tree = new long[values.length + 1];
        for (int i = 1; i < tree.length; i++) {
            tree[i] += values[i - 1];
            int parent = i + (i & -i);
            if (parent < tree.length) tree[parent] += tree[i];
        }
    }

    /** O(log n). */
    public void add(int index, long delta) {
        for (int i = index + 1; i < tree.length; i += i & -i) tree[i] += delta;
    }

    /** Sum of positions 0..index. An index of -1 gives 0. O(log n). */
    public long prefixSum(int index) {
        long sum = 0;
        for (int i = index + 1; i > 0; i -= i & -i) sum += tree[i];
        return sum;
    }

    /** Sum of positions from..to, both inclusive. */
    public long rangeSum(int from, int to) {
        return prefixSum(to) - prefixSum(from - 1);
    }

    /**
     * Smallest index whose prefix sum is at least target, or the array length if there is none.
     * Requires non-negative values and target > 0. Target: O(log n) in one descent, without binary search on prefixSum.
     */
    public int lowerBound(long target) {
        int position = 0;
        for (int step = Integer.highestOneBit(tree.length); step > 0; step >>= 1) {
            if (position + step < tree.length && tree[position + step] < target) {
                position += step;
                target -= tree[position];
            }
        }
        return position;
    }
}
