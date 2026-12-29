package com.graphs.problems.p2_bfs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ZeroOneMatrixTest {
    @Test
    void distanceGrowsAwayFromZeros() {
        assertArrayEquals(new int[][] {{0, 0, 0}, {0, 1, 0}, {1, 2, 1}},
                ZeroOneMatrix.updateMatrix(new int[][] {{0, 0, 0}, {0, 1, 0}, {1, 1, 1}}));
    }

    @Test
    void usesTheNearestZero() {
        assertArrayEquals(new int[][] {{0, 1, 2, 1, 0}},
                ZeroOneMatrix.updateMatrix(new int[][] {{0, 1, 1, 1, 0}}));
    }
}
