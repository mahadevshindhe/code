package com.graphs.problems.p3_cycles_bipartite;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class EventualSafeStatesTest {
    @Test
    void excludesVerticesThatReachACycle() {
        assertEquals(List.of(2, 4, 5, 6), EventualSafeStates.eventualSafeNodes(new int[][] {{1, 2}, {2, 3}, {5}, {0}, {5}, {}, {}}));
    }

    @Test
    void selfLoopIsUnsafe() {
        assertEquals(List.of(4), EventualSafeStates.eventualSafeNodes(new int[][] {{1, 2, 3, 4}, {1, 2}, {3, 4}, {0, 4}, {}}));
    }
}
