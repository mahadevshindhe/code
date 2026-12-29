package com.graphs.labs;

import static com.graphs.labs.Lab01Representations.adjacencyList;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class Lab08ConnectivityTest {
    @Test
    void findsStronglyConnectedComponentsSinksFirst() {
        // {0,1,2} is a cycle that leads into the cycle {3,4}
        var adj = adjacencyList(5, new int[][] {{0, 1}, {1, 2}, {2, 0}, {2, 3}, {3, 4}, {4, 3}}, true);
        List<Set<Integer>> components = Lab08Connectivity.stronglyConnectedComponents(adj).stream()
                .map(Set::copyOf).collect(Collectors.toList());
        assertEquals(List.of(Set.of(3, 4), Set.of(0, 1, 2)), components);
    }

    @Test
    void parallelEdgesAreNotBridges() {
        assertEquals(List.of(2), Lab08Connectivity.bridges(3, new int[][] {{0, 1}, {0, 1}, {1, 2}}));
    }

    @Test
    void matchesBruteForceOnRandomGraphs() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            int n = 1 + random.nextInt(7);
            int[][] edges = new int[random.nextInt(10)][];
            for (int i = 0; i < edges.length; i++) edges[i] = new int[] {random.nextInt(n), random.nextInt(n)};
            int before = components(n, edges, -1, -1);

            List<Integer> bridges = new ArrayList<>();
            for (int i = 0; i < edges.length; i++) {
                if (components(n, edges, i, -1) > before) bridges.add(i);
            }
            Set<Integer> cutVertices = new TreeSet<>();
            for (int v = 0; v < n; v++) {
                // the removed vertex still counts as one isolated component
                if (components(n, edges, -1, v) - 1 > before) cutVertices.add(v);
            }
            assertEquals(bridges, Lab08Connectivity.bridges(n, edges));
            assertEquals(cutVertices, Lab08Connectivity.articulationPoints(n, edges));
        }
    }

    private static int components(int n, int[][] edges, int skipEdge, int skipVertex) {
        Lab05UnionFind sets = new Lab05UnionFind(n);
        for (int i = 0; i < edges.length; i++) {
            if (i != skipEdge && edges[i][0] != skipVertex && edges[i][1] != skipVertex) {
                sets.union(edges[i][0], edges[i][1]);
            }
        }
        return sets.components();
    }
}
