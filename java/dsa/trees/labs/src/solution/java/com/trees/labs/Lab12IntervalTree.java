package com.trees.labs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Finds every interval that overlaps a range. A balanced BST ordered by start, where each node also stores the
 * largest end in its subtree. The tree is implicit: the root of a slice of the sorted array is its middle element.
 */
public final class Lab12IntervalTree {

    /** Both ends inclusive. */
    public record Interval(int start, int end) {}

    private final List<Interval> sorted; // by start
    private final int[] maxEnd;          // maxEnd[mid] is the largest end in the slice whose middle is mid

    /** O(n log n). */
    public Lab12IntervalTree(List<Interval> intervals) {
        sorted = new ArrayList<>(intervals);
        sorted.sort(Comparator.comparingInt(Interval::start));
        maxEnd = new int[sorted.size()];
        build(0, sorted.size() - 1);
    }

    /** Overlapping intervals ordered by start. O(min(n, k log n)) for k results, so skip whole subtrees. */
    public List<Interval> overlapping(int from, int to) {
        List<Interval> out = new ArrayList<>();
        search(0, sorted.size() - 1, from, to, out);
        return out;
    }

    private int build(int low, int high) {
        if (low > high) return Integer.MIN_VALUE;
        int mid = (low + high) >>> 1;
        maxEnd[mid] = Math.max(sorted.get(mid).end(), Math.max(build(low, mid - 1), build(mid + 1, high)));
        return maxEnd[mid];
    }

    private void search(int low, int high, int from, int to, List<Interval> out) {
        if (low > high) return;
        int mid = (low + high) >>> 1;
        if (maxEnd[mid] < from) return; // everything here ends too early
        search(low, mid - 1, from, to, out);
        Interval interval = sorted.get(mid);
        if (interval.start() > to) return; // everything to the right starts too late
        if (interval.end() >= from) out.add(interval);
        search(mid + 1, high, from, to, out);
    }
}
