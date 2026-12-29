package com.graphs.labs;

import static com.graphs.labs.Lab01Representations.adjacencyList;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class Lab03CyclesAndBipartiteTest {
    private static final int[][] TRIANGLE = {{0, 1}, {1, 2}, {2, 0}};
    private static final int[][] SQUARE = {{0, 1}, {1, 2}, {2, 3}, {3, 0}};
    private static final int[][] DIAMOND = {{0, 1}, {0, 2}, {1, 3}, {2, 3}};

    @Test
    void undirectedCycle() {
        assertTrue(Lab03CyclesAndBipartite.hasCycleUndirected(adjacencyList(3, TRIANGLE, false)));
        assertFalse(Lab03CyclesAndBipartite.hasCycleUndirected(adjacencyList(4, new int[][] {{0, 1}, {2, 3}}, false)));
    }

    @Test
    void directedDiamondIsNotACycle() {
        assertFalse(Lab03CyclesAndBipartite.hasCycleDirected(adjacencyList(4, DIAMOND, true)));
        assertTrue(Lab03CyclesAndBipartite.hasCycleDirected(adjacencyList(3, TRIANGLE, true)));
        assertTrue(Lab03CyclesAndBipartite.hasCycleDirected(adjacencyList(1, new int[][] {{0, 0}}, true)));
    }

    @Test
    void onlyOddCyclesBreakTwoColouring() {
        assertArrayEquals(new int[] {0, 1, 0, 1},
                Lab03CyclesAndBipartite.twoColour(adjacencyList(4, SQUARE, false)).orElseThrow());
        assertTrue(Lab03CyclesAndBipartite.twoColour(adjacencyList(3, TRIANGLE, false)).isEmpty());
    }
}
