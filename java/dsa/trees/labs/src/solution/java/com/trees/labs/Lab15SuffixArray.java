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
        this.text = text;
        int n = text.length();
        Integer[] order = new Integer[n];
        int[] rank = new int[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
            rank[i] = text.charAt(i);
        }
        for (int length = 1; ; length *= 2) {
            int[] old = rank;
            int half = length;
            Comparator<Integer> byTwoHalves = Comparator.<Integer>comparingInt(i -> old[i])
                    .thenComparingInt(i -> i + half < n ? old[i + half] : -1);
            Arrays.sort(order, byTwoHalves);
            rank = new int[n];
            for (int i = 1; i < n; i++) {
                rank[order[i]] = rank[order[i - 1]] + (byTwoHalves.compare(order[i - 1], order[i]) < 0 ? 1 : 0);
            }
            if (n == 0 || rank[order[n - 1]] == n - 1) break; // every suffix has its own rank
        }
        suffixes = new int[n];
        for (int i = 0; i < n; i++) suffixes[i] = order[i];

        lcp = new int[n];
        int shared = 0;
        for (int i = 0; i < n; i++) { // in text order, shared drops by at most 1 each step
            if (rank[i] == 0) {
                shared = 0;
                continue;
            }
            int j = suffixes[rank[i] - 1];
            while (i + shared < n && j + shared < n && text.charAt(i + shared) == text.charAt(j + shared)) shared++;
            lcp[rank[i]] = shared;
            if (shared > 0) shared--;
        }
    }

    public int[] suffixes() {
        return suffixes.clone();
    }

    /** Target: O(m log n) for a pattern of length m. */
    public boolean contains(String pattern) {
        int low = 0;
        int high = suffixes.length;
        while (low < high) { // first suffix that is not smaller than pattern
            int mid = (low + high) >>> 1;
            String head = text.substring(suffixes[mid], Math.min(text.length(), suffixes[mid] + pattern.length()));
            if (head.compareTo(pattern) < 0) low = mid + 1;
            else high = mid;
        }
        return pattern.isEmpty() || low < suffixes.length && text.startsWith(pattern, suffixes[low]);
    }

    /** Number of different non-empty substrings. Target: O(n). */
    public long distinctSubstrings() {
        long count = 0;
        for (int i = 0; i < suffixes.length; i++) count += text.length() - suffixes[i] - lcp[i];
        return count;
    }

    /** The longest substring that occurs at least twice (overlaps allowed), or "". Target: O(n). */
    public String longestRepeated() {
        int best = 0;
        for (int i = 1; i < lcp.length; i++) if (lcp[i] > lcp[best]) best = i;
        return lcp.length == 0 ? "" : text.substring(suffixes[best], suffixes[best] + lcp[best]);
    }
}
