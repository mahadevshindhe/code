package com.graphs.problems.p7_mst;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MinCostConnectPointsTest {
    @Test
    void fivePoints() {
        assertEquals(20, MinCostConnectPoints.minCostConnectPoints(new int[][] {{0, 0}, {2, 2}, {3, 10}, {5, 2}, {7, 0}}));
    }

    @Test
    void negativeCoordinates() {
        assertEquals(18, MinCostConnectPoints.minCostConnectPoints(new int[][] {{3, 12}, {-2, 5}, {-4, 1}}));
    }

    @Test
    void singlePoint() {
        assertEquals(0, MinCostConnectPoints.minCostConnectPoints(new int[][] {{0, 0}}));
    }
}
