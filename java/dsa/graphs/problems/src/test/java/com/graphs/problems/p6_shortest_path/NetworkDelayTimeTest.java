package com.graphs.problems.p6_shortest_path;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NetworkDelayTimeTest {
    @Test
    void waitsForTheSlowestNode() {
        assertEquals(2, NetworkDelayTime.networkDelayTime(new int[][] {{2, 1, 1}, {2, 3, 1}, {3, 4, 1}}, 4, 2));
    }

    @Test
    void indirectRouteIsFaster() {
        assertEquals(3, NetworkDelayTime.networkDelayTime(new int[][] {{1, 2, 10}, {1, 3, 1}, {3, 2, 2}}, 3, 1));
    }

    @Test
    void unreachableNode() {
        assertEquals(-1, NetworkDelayTime.networkDelayTime(new int[][] {{1, 2, 1}}, 2, 2));
    }
}
