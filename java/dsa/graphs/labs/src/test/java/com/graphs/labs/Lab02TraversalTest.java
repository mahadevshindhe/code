package com.graphs.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class Lab02TraversalTest {
    // 0-1-3, 0-2-3, and 4 alone
    private final List<List<Integer>> adj =
            Lab01Representations.adjacencyList(5, new int[][] {{0, 1}, {0, 2}, {1, 3}, {2, 3}}, false);

    @Test
    void bfsGoesLevelByLevel() {
        assertEquals(List.of(0, 1, 2, 3), Lab02Traversal.bfs(adj, 0));
    }

    @Test
    void bothDfsVersionsGoDeepFirst() {
        assertEquals(List.of(0, 1, 3, 2), Lab02Traversal.dfsRecursive(adj, 0));
        assertEquals(List.of(0, 1, 3, 2), Lab02Traversal.dfsIterative(adj, 0));
    }

    @Test
    void shortestPathHandlesUnreachableAndSameVertex() {
        assertEquals(List.of(0, 1, 3), Lab02Traversal.shortestPath(adj, 0, 3));
        assertEquals(List.of(), Lab02Traversal.shortestPath(adj, 0, 4));
        assertEquals(List.of(2), Lab02Traversal.shortestPath(adj, 2, 2));
    }

    @Test
    void countsIsolatedVertexAsComponent() {
        assertEquals(2, Lab02Traversal.countComponents(adj));
    }
}
