package com.graphs.problems.p1_traversal;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class NumberOfIslandsTest {
    @Test
    void countsSeparateIslands() {
        assertEquals(3, NumberOfIslands.numIslands(grid("11000", "11000", "00100", "00011")));
    }

    @Test
    void oneIslandWithABend() {
        assertEquals(1, NumberOfIslands.numIslands(grid("111", "101", "100")));
    }

    @Test
    void diagonalLandDoesNotConnect() {
        assertEquals(2, NumberOfIslands.numIslands(grid("10", "01")));
    }

    @Test
    void allWater() {
        assertEquals(0, NumberOfIslands.numIslands(grid("00")));
    }

    private static char[][] grid(String... rows) {
        return Arrays.stream(rows).map(String::toCharArray).toArray(char[][]::new);
    }
}
