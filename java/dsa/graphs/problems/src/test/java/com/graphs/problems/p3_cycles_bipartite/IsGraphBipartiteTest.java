package com.graphs.problems.p3_cycles_bipartite;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class IsGraphBipartiteTest {
    @Test
    void evenCycle() {
        assertTrue(IsGraphBipartite.isBipartite(new int[][] {{1, 3}, {0, 2}, {1, 3}, {0, 2}}));
    }

    @Test
    void oddCycle() {
        assertFalse(IsGraphBipartite.isBipartite(new int[][] {{1, 2, 3}, {0, 2}, {0, 1, 3}, {0, 2}}));
    }

    @Test
    void oddCycleInASecondComponent() {
        assertFalse(IsGraphBipartite.isBipartite(new int[][] {{1}, {0}, {3, 4}, {2, 4}, {2, 3}}));
    }
}
