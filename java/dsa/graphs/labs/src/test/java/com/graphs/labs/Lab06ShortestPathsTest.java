package com.graphs.labs;

import static com.graphs.labs.Lab01Representations.weightedAdjacencyList;
import static com.graphs.labs.Lab06ShortestPaths.INF;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class Lab06ShortestPathsTest {
    @Test
    void prefersCheaperLongerRoute() {
        int[][] edges = {{0, 1, 10}, {0, 2, 1}, {2, 1, 2}};
        assertArrayEquals(new long[] {0, 3, 1, INF},
                Lab06ShortestPaths.dijkstra(weightedAdjacencyList(4, edges, true), 0));
    }

    @Test
    void dijkstraRejectsNegativeWeights() {
        var adj = weightedAdjacencyList(2, new int[][] {{0, 1, -1}}, true);
        assertThrows(IllegalArgumentException.class, () -> Lab06ShortestPaths.dijkstra(adj, 0));
    }

    @Test
    void bellmanFordHandlesNegativeEdgesAndCycles() {
        assertArrayEquals(new long[] {0, 1, 4},
                Lab06ShortestPaths.bellmanFord(3, new int[][] {{0, 1, 5}, {0, 2, 4}, {2, 1, -3}}, 0).orElseThrow());
        assertTrue(Lab06ShortestPaths.bellmanFord(2, new int[][] {{0, 1, 1}, {1, 0, -2}}, 0).isEmpty());
    }

    @Test
    void algorithmsAgreeOnRandomGraphs() {
        Random random = new Random(42);
        for (int round = 0; round < 200; round++) {
            int n = 1 + random.nextInt(8);
            int maxWeight = round % 2 == 0 ? 1 : 20;
            int[][] edges = new int[random.nextInt(20)][];
            for (int i = 0; i < edges.length; i++) {
                edges[i] = new int[] {random.nextInt(n), random.nextInt(n), random.nextInt(maxWeight + 1)};
            }
            var adj = weightedAdjacencyList(n, edges, true);
            long[] expected = Lab06ShortestPaths.dijkstra(adj, 0);
            assertArrayEquals(expected, Lab06ShortestPaths.bellmanFord(n, edges, 0).orElseThrow());
            assertArrayEquals(expected, Lab06ShortestPaths.floydWarshall(n, edges)[0]);
            if (maxWeight == 1) assertArrayEquals(expected, Lab06ShortestPaths.zeroOneBfs(adj, 0));
        }
    }
}
