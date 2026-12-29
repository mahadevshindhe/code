package com.graphs.problems.p6_shortest_path;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FindTheCityTest {
    @Test
    void tieGoesToTheLargerCity() {
        assertEquals(3, FindTheCity.findTheCity(4, new int[][] {{0, 1, 3}, {1, 2, 1}, {1, 3, 4}, {2, 3, 1}}, 4));
    }

    @Test
    void fewestNeighboursWins() {
        assertEquals(0, FindTheCity.findTheCity(5, new int[][] {{0, 1, 2}, {0, 4, 8}, {1, 2, 3}, {1, 4, 2}, {2, 3, 1}, {3, 4, 1}}, 2));
    }
}
