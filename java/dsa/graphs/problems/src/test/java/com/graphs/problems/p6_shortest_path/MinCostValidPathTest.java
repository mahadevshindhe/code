package com.graphs.problems.p6_shortest_path;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MinCostValidPathTest {
    @Test
    void changesThreeArrows() {
        assertEquals(3, MinCostValidPath.minCost(new int[][] {{1, 1, 1, 1}, {2, 2, 2, 2}, {1, 1, 1, 1}, {2, 2, 2, 2}}));
    }

    @Test
    void alreadyValid() {
        assertEquals(0, MinCostValidPath.minCost(new int[][] {{1, 1, 3}, {3, 2, 2}, {1, 1, 4}}));
    }

    @Test
    void oneChange() {
        assertEquals(1, MinCostValidPath.minCost(new int[][] {{1, 2}, {4, 3}}));
    }
}
