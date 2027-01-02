package com.trees.labs;

import java.util.Arrays;
import java.util.Comparator;

/** All suffixes in sorted order: the compact replacement for a suffix tree. */
public final class Lab15SuffixArray {

    private final String text;
    private final int[] suffixes; // start positions, ordered by the suffix that begins there
    private final int[] lcp;      // lcp[i]: characters shared by suffixes[i - 1] and suffixes[i]; lcp[0] = 0

    /** Target: O(n log^2 n) by doubling the compared length, and O(n) for lcp (Kasai). */
    public Lab15SuffixArray(String text) {
        throw new UnsupportedOperationException("TODO");
    }

    public int[] suffixes() {
        return suffixes.clone();
    }

    /** Target: O(m log n) for a pattern of length m. */
    public boolean contains(String pattern) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Number of different non-empty substrings. Target: O(n). */
    public long distinctSubstrings() {
        throw new UnsupportedOperationException("TODO");
    }

    /** The longest substring that occurs at least twice (overlaps allowed), or "". Target: O(n). */
    public String longestRepeated() {
        throw new UnsupportedOperationException("TODO");
    }
}
