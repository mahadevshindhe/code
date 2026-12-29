package com.graphs.problems.p8_connectivity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MinimumFlightsToAddTest {
    @Test
    void oneFlightPerUnreachableSource() {
        assertEquals(2, MinimumFlightsToAdd.minimumFlights(5, new int[][] {{0, 1}, {2, 3}, {4, 3}}, 0));
    }

    @Test
    void aCycleNeedsOnlyOneFlight() {
        assertEquals(1, MinimumFlightsToAdd.minimumFlights(4, new int[][] {{0, 1}, {2, 3}, {3, 2}}, 0));
    }

    @Test
    void startInTheMiddleStillNeedsItsUpstream() {
        assertEquals(1, MinimumFlightsToAdd.minimumFlights(3, new int[][] {{0, 1}, {1, 2}}, 1));
    }

    @Test
    void alreadyReachable() {
        assertEquals(0, MinimumFlightsToAdd.minimumFlights(3, new int[][] {{0, 1}, {1, 2}, {2, 0}}, 2));
    }
}
