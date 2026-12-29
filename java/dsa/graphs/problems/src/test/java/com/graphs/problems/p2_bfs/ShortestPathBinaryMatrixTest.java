package com.graphs.problems.p2_bfs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ShortestPathBinaryMatrixTest {
    @Test
    void movesDiagonally() {
        assertEquals(2, ShortestPathBinaryMatrix.shortestPathBinaryMatrix(new int[][] {{0, 1}, {1, 0}}));
    }

    @Test
    void goesAroundWalls() {
        assertEquals(4, ShortestPathBinaryMatrix.shortestPathBinaryMatrix(new int[][] {{0, 0, 0}, {1, 1, 0}, {1, 1, 0}}));
    }

    @Test
    void blockedStart() {
        assertEquals(-1, ShortestPathBinaryMatrix.shortestPathBinaryMatrix(new int[][] {{1, 0}, {0, 0}}));
    }

    @Test
    void singleOpenCell() {
        assertEquals(1, ShortestPathBinaryMatrix.shortestPathBinaryMatrix(new int[][] {{0}}));
    }
}
