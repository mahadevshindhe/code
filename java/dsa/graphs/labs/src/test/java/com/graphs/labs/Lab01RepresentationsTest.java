package com.graphs.labs;

import static org.junit.jupiter.api.Assertions.*;

import com.graphs.labs.Lab01Representations.Edge;
import java.util.List;
import org.junit.jupiter.api.Test;

class Lab01RepresentationsTest {
    private static final int[][] EDGES = {{0, 1}, {0, 2}, {1, 2}};

    @Test
    void adjacencyListRespectsDirection() {
        assertEquals(List.of(List.of(1, 2), List.of(2), List.of()),
                Lab01Representations.adjacencyList(3, EDGES, true));
        assertEquals(List.of(List.of(1, 2), List.of(0, 2), List.of(0, 1)),
                Lab01Representations.adjacencyList(3, EDGES, false));
    }

    @Test
    void matrixIsSymmetricOnlyWhenUndirected() {
        assertFalse(Lab01Representations.adjacencyMatrix(3, EDGES, true)[2][0]);
        assertTrue(Lab01Representations.adjacencyMatrix(3, EDGES, false)[2][0]);
    }

    @Test
    void weightedListKeepsWeights() {
        assertEquals(List.of(List.of(new Edge(1, 7)), List.of(new Edge(0, 7))),
                Lab01Representations.weightedAdjacencyList(2, new int[][] {{0, 1, 7}}, false));
    }

    @Test
    void countsIncomingEdges() {
        assertArrayEquals(new int[] {0, 1, 2},
                Lab01Representations.inDegrees(Lab01Representations.adjacencyList(3, EDGES, true)));
    }
}
