package com.graphs.labs;

import static com.graphs.labs.Lab01Representations.adjacencyList;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class Lab04TopologicalSortTest {
    private static final int[][] EDGES = {{5, 2}, {5, 0}, {4, 0}, {4, 1}, {2, 3}, {3, 1}};

    @Test
    void everyEdgePointsForward() {
        List<List<Integer>> adj = adjacencyList(6, EDGES, true);
        assertValid(Lab04TopologicalSort.kahn(adj).orElseThrow());
        assertValid(Lab04TopologicalSort.dfs(adj).orElseThrow());
    }

    @Test
    void cycleHasNoOrder() {
        List<List<Integer>> adj = adjacencyList(3, new int[][] {{0, 1}, {1, 2}, {2, 1}}, true);
        assertTrue(Lab04TopologicalSort.kahn(adj).isEmpty());
        assertTrue(Lab04TopologicalSort.dfs(adj).isEmpty());
    }

    private static void assertValid(List<Integer> order) {
        assertEquals(6, order.stream().distinct().count());
        for (int[] e : EDGES) assertTrue(order.indexOf(e[0]) < order.indexOf(e[1]), order.toString());
    }
}
