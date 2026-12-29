package com.graphs.problems.p1_traversal;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FloodFillTest {
    @Test
    void fillsOnlyTheConnectedRegion() {
        assertArrayEquals(new int[][] {{2, 2, 2}, {2, 2, 0}, {2, 0, 1}},
                FloodFill.floodFill(new int[][] {{1, 1, 1}, {1, 1, 0}, {1, 0, 1}}, 1, 1, 2));
    }

    @Test
    void sameColourChangesNothing() {
        assertArrayEquals(new int[][] {{3, 3}, {3, 0}},
                FloodFill.floodFill(new int[][] {{3, 3}, {3, 0}}, 0, 0, 3));
    }
}
