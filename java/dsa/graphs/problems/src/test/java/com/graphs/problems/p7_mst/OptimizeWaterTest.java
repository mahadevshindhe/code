package com.graphs.problems.p7_mst;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class OptimizeWaterTest {
    @Test
    void oneWellAndTwoPipes() {
        assertEquals(3, OptimizeWater.minCostToSupplyWater(3, new int[] {1, 2, 2}, new int[][] {{1, 2, 1}, {2, 3, 1}}));
    }

    @Test
    void wellsBeatExpensivePipes() {
        assertEquals(2, OptimizeWater.minCostToSupplyWater(2, new int[] {1, 1}, new int[][] {{1, 2, 5}}));
    }

    @Test
    void noPipes() {
        assertEquals(7, OptimizeWater.minCostToSupplyWater(2, new int[] {3, 4}, new int[][] {}));
    }
}
