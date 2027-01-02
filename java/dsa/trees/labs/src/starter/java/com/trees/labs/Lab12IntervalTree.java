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
        throw new UnsupportedOperationException("TODO");
    }

    /** Overlapping intervals ordered by start. O(min(n, k log n)) for k results, so skip whole subtrees. */
    public List<Interval> overlapping(int from, int to) {
        throw new UnsupportedOperationException("TODO");
    }
}
