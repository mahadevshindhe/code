package com.graphs.labs;

import static com.graphs.labs.Lab01Representations.weightedAdjacencyList;
import static org.junit.jupiter.api.Assertions.*;

import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class Lab07MinimumSpanningTreeTest {
    @Test
    void bothAlgorithmsFindTheMinimum() {
        int[][] edges = {{0, 1, 4}, {0, 2, 1}, {1, 2, 2}, {1, 3, 5}, {2, 3, 8}};
        assertEquals(OptionalLong.of(8), Lab07MinimumSpanningTree.kruskal(4, edges));
        assertEquals(OptionalLong.of(8), Lab07MinimumSpanningTree.prim(weightedAdjacencyList(4, edges, false)));
    }

    @Test
    void disconnectedGraphHasNoSpanningTree() {
        int[][] edges = {{0, 1, 4}};
        assertTrue(Lab07MinimumSpanningTree.kruskal(3, edges).isEmpty());
        assertTrue(Lab07MinimumSpanningTree.prim(weightedAdjacencyList(3, edges, false)).isEmpty());
    }
}
