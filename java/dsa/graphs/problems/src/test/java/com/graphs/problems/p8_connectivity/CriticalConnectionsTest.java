package com.graphs.problems.p8_connectivity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class CriticalConnectionsTest {
    @Test
    void edgeOutsideTheCycle() {
        assertEquals(Set.of(Set.of(1, 3)), solve(4, List.of(List.of(0, 1), List.of(1, 2), List.of(2, 0), List.of(1, 3))));
    }

    @Test
    void everyEdgeOfAPath() {
        assertEquals(Set.of(Set.of(0, 1), Set.of(1, 2)), solve(3, List.of(List.of(0, 1), List.of(1, 2))));
    }

    @Test
    void cycleHasNone() {
        assertEquals(Set.of(), solve(3, List.of(List.of(0, 1), List.of(1, 2), List.of(2, 0))));
    }

    @Test
    void bridgeJoiningTwoCycles() {
        assertEquals(Set.of(Set.of(2, 3)), solve(6, List.of(
                List.of(0, 1), List.of(1, 2), List.of(2, 0), List.of(2, 3), List.of(3, 4), List.of(4, 5), List.of(5, 3))));
    }

    private static Set<Set<Integer>> solve(int n, List<List<Integer>> connections) {
        List<List<Integer>> critical = CriticalConnections.criticalConnections(n, connections);
        Set<Set<Integer>> result = new HashSet<>();
        for (List<Integer> edge : critical) result.add(Set.copyOf(edge));
        assertEquals(critical.size(), result.size(), "no duplicates");
        return result;
    }
}
