package com.trees.labs;

/** Range add, range sum and range minimum, each O(log n). Ranges are inclusive at both ends. */
public final class Lab10LazySegmentTree {

    private final int n;
    private final long[] sum;
    private final long[] min;
    private final long[] pending; // add still owed to the children; this node's own sum and min already include it

    public Lab10LazySegmentTree(long[] values) {
        throw new UnsupportedOperationException("TODO");
    }

    public void add(int from, int to, long delta) {
        throw new UnsupportedOperationException("TODO");
    }

    public long sum(int from, int to) {
        throw new UnsupportedOperationException("TODO");
    }

    public long min(int from, int to) {
        throw new UnsupportedOperationException("TODO");
    }
}
