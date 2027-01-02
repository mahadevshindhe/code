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
        sorted = Arrays.stream(values).sorted().distinct().toArray();
        versions = new Node[values.length + 1];
        for (int i = 0; i < values.length; i++) {
            versions[i + 1] = increment(versions[i], 0, sorted.length - 1, Arrays.binarySearch(sorted, values[i]));
        }
    }

    /** The k-th smallest value (k from 1) among positions from..to, both inclusive. Target: O(log n). */
    public int kthSmallest(int from, int to, int k) {
        Node before = versions[from];
        Node after = versions[to + 1];
        int low = 0;
        int high = sorted.length - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            int onLeft = count(after.left) - count(before == null ? null : before.left);
            if (k <= onLeft) {
                after = after.left;
                before = before == null ? null : before.left;
                high = mid;
            } else {
                k -= onLeft;
                after = after.right;
                before = before == null ? null : before.right;
                low = mid + 1;
            }
        }
        return sorted[low];
    }

    private static int count(Node n) {
        return n == null ? 0 : n.count;
    }

    /** A null node is an empty subtree. */
    private static Node increment(Node n, int low, int high, int position) {
        Node left = n == null ? null : n.left;
        Node right = n == null ? null : n.right;
        if (low < high) {
            int mid = (low + high) >>> 1;
            if (position <= mid) left = increment(left, low, mid, position);
            else right = increment(right, mid + 1, high, position);
        }
        return new Node(count(n) + 1, left, right);
    }
}
