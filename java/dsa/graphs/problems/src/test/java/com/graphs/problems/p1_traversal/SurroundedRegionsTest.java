package com.graphs.problems.p1_traversal;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class SurroundedRegionsTest {
    @Test
    void flipsOnlySurroundedRegions() {
        char[][] board = grid("XXXX", "XOOX", "XXOX", "XOXX");
        SurroundedRegions.solve(board);
        assertArrayEquals(grid("XXXX", "XXXX", "XXXX", "XOXX"), board);
    }

    @Test
    void regionReachingTheBorderSurvives() {
        char[][] board = grid("XOX", "XOX", "XXX");
        SurroundedRegions.solve(board);
        assertArrayEquals(grid("XOX", "XOX", "XXX"), board);
    }

    private static char[][] grid(String... rows) {
        return Arrays.stream(rows).map(String::toCharArray).toArray(char[][]::new);
    }
}
