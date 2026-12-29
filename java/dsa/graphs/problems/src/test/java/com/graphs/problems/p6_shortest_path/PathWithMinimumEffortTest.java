package com.graphs.problems.p6_shortest_path;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PathWithMinimumEffortTest {
    @Test
    void choosesTheGentlestRoute() {
        assertEquals(2, PathWithMinimumEffort.minimumEffortPath(new int[][] {{1, 2, 2}, {3, 8, 2}, {5, 3, 5}}));
    }

    @Test
    void longFlatRouteCostsNothing() {
        assertEquals(0, PathWithMinimumEffort.minimumEffortPath(new int[][] {
                {1, 2, 1, 1, 1}, {1, 2, 1, 2, 1}, {1, 2, 1, 2, 1}, {1, 2, 1, 2, 1}, {1, 1, 1, 2, 1}}));
    }

    @Test
    void singleCell() {
        assertEquals(0, PathWithMinimumEffort.minimumEffortPath(new int[][] {{5}}));
    }
}
