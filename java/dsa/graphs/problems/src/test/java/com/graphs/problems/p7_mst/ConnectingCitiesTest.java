package com.graphs.problems.p7_mst;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConnectingCitiesTest {
    @Test
    void skipsTheExpensiveEdge() {
        assertEquals(6, ConnectingCities.minimumCost(3, new int[][] {{1, 2, 5}, {1, 3, 6}, {2, 3, 1}}));
    }

    @Test
    void disconnected() {
        assertEquals(-1, ConnectingCities.minimumCost(4, new int[][] {{1, 2, 3}, {3, 4, 4}}));
    }
}
