package com.trees.labs;

/** Range add, range sum and range minimum, each O(log n). Ranges are inclusive at both ends. */
public final class Lab10LazySegmentTree {

    private final int n;
    private final long[] sum;
    private final long[] min;
    private final long[] pending; // add still owed to the children; this node's own sum and min already include it

    public Lab10LazySegmentTree(long[] values) {
        n = values.length;
        sum = new long[4 * n];
        min = new long[4 * n];
        pending = new long[4 * n];
        build(1, 0, n - 1, values);
    }

    public void add(int from, int to, long delta) {
        add(1, 0, n - 1, from, to, delta);
    }

    public long sum(int from, int to) {
        return sum(1, 0, n - 1, from, to);
    }

    public long min(int from, int to) {
        return min(1, 0, n - 1, from, to);
    }

    private void build(int node, int low, int high, long[] values) {
        if (low == high) {
            sum[node] = min[node] = values[low];
            return;
        }
        int mid = (low + high) >>> 1;
        build(2 * node, low, mid, values);
        build(2 * node + 1, mid + 1, high, values);
        pull(node);
    }

    private void add(int node, int low, int high, int from, int to, long delta) {
        if (to < low || high < from) return;
        if (from <= low && high <= to) {
            apply(node, low, high, delta);
            return;
        }
        push(node, low, high);
        int mid = (low + high) >>> 1;
        add(2 * node, low, mid, from, to, delta);
        add(2 * node + 1, mid + 1, high, from, to, delta);
        pull(node);
    }

    private long sum(int node, int low, int high, int from, int to) {
        if (to < low || high < from) return 0;
        if (from <= low && high <= to) return sum[node];
        push(node, low, high);
        int mid = (low + high) >>> 1;
        return sum(2 * node, low, mid, from, to) + sum(2 * node + 1, mid + 1, high, from, to);
    }

    private long min(int node, int low, int high, int from, int to) {
        if (to < low || high < from) return Long.MAX_VALUE;
        if (from <= low && high <= to) return min[node];
        push(node, low, high);
        int mid = (low + high) >>> 1;
        return Math.min(min(2 * node, low, mid, from, to), min(2 * node + 1, mid + 1, high, from, to));
    }

    private void apply(int node, int low, int high, long delta) {
        sum[node] += delta * (high - low + 1);
        min[node] += delta;
        pending[node] += delta;
    }

    private void push(int node, int low, int high) {
        if (pending[node] == 0) return;
        int mid = (low + high) >>> 1;
        apply(2 * node, low, mid, pending[node]);
        apply(2 * node + 1, mid + 1, high, pending[node]);
        pending[node] = 0;
    }

    private void pull(int node) {
        sum[node] = sum[2 * node] + sum[2 * node + 1];
        min[node] = Math.min(min[2 * node], min[2 * node + 1]);
    }
}
