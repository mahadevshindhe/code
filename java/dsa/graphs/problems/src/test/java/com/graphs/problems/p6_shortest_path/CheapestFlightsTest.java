package com.graphs.problems.p6_shortest_path;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CheapestFlightsTest {
    private static final int[][] FLIGHTS = {{0, 1, 100}, {1, 2, 100}, {2, 0, 100}, {1, 3, 600}, {2, 3, 200}};

    @Test
    void stopLimitRulesOutTheCheapestRoute() {
        assertEquals(700, CheapestFlights.findCheapestPrice(4, FLIGHTS, 0, 3, 1));
    }

    @Test
    void moreStopsAllowTheCheaperRoute() {
        assertEquals(400, CheapestFlights.findCheapestPrice(4, FLIGHTS, 0, 3, 2));
    }

    @Test
    void onePassMustNotChainEdges() {
        assertEquals(500, CheapestFlights.findCheapestPrice(3, new int[][] {{0, 1, 100}, {1, 2, 100}, {0, 2, 500}}, 0, 2, 0));
    }

    @Test
    void noRoute() {
        assertEquals(-1, CheapestFlights.findCheapestPrice(3, new int[][] {{0, 1, 100}}, 0, 2, 1));
    }
}
