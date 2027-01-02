package com.trees.labs;

/** Range minimum on data that never changes: O(n log n) to build, O(1) per query. */
public final class Lab11SparseTable {

    private final int[][] table; // table[k][i] is the minimum of the 2^k values starting at i

    public Lab11SparseTable(int[] values) {
        int n = values.length;
        table = new int[32 - Integer.numberOfLeadingZeros(n)][];
        table[0] = values.clone();
        for (int k = 1; k < table.length; k++) {
            table[k] = new int[n - (1 << k) + 1];
            for (int i = 0; i < table[k].length; i++) {
                table[k][i] = Math.min(table[k - 1][i], table[k - 1][i + (1 << (k - 1))]);
            }
        }
    }

    /** Minimum of positions from..to, both inclusive. Target: O(1). */
    public int min(int from, int to) {
        int k = 31 - Integer.numberOfLeadingZeros(to - from + 1);
        return Math.min(table[k][from], table[k][to - (1 << k) + 1]); // overlap is harmless for min
    }
}
