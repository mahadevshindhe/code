package com.graphs.problems.p5_union_find;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RedundantConnectionTest {
    @Test
    void triangle() {
        assertArrayEquals(new int[] {2, 3}, RedundantConnection.findRedundantConnection(new int[][] {{1, 2}, {1, 3}, {2, 3}}));
    }

    @Test
    void cycleWithATail() {
        assertArrayEquals(new int[] {1, 4}, RedundantConnection.findRedundantConnection(new int[][] {{1, 2}, {2, 3}, {3, 4}, {1, 4}, {1, 5}}));
    }
}
