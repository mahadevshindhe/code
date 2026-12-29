package com.graphs.problems.p2_bfs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RottingOrangesTest {
    @Test
    void spreadsLevelByLevel() {
        assertEquals(4, RottingOranges.orangesRotting(new int[][] {{2, 1, 1}, {1, 1, 0}, {0, 1, 1}}));
    }

    @Test
    void unreachableOrange() {
        assertEquals(-1, RottingOranges.orangesRotting(new int[][] {{2, 1, 1}, {0, 1, 1}, {1, 0, 1}}));
    }

    @Test
    void severalSourcesSpreadTogether() {
        assertEquals(2, RottingOranges.orangesRotting(new int[][] {{2, 1, 1, 1, 2}}));
    }

    @Test
    void nothingFresh() {
        assertEquals(0, RottingOranges.orangesRotting(new int[][] {{0, 2}}));
    }
}
