package com.graphs.problems.p8_connectivity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class CriticalCitiesTest {
    @Test
    void cycleWithATail() {
        assertEquals(List.of(1, 3), CriticalCities.criticalCities(5, new int[][] {{0, 1}, {1, 2}, {2, 0}, {1, 3}, {3, 4}}));
    }

    @Test
    void rootOfTheSearchCanBeCritical() {
        assertEquals(List.of(0), CriticalCities.criticalCities(3, new int[][] {{0, 1}, {0, 2}}));
    }

    @Test
    void cycleHasNone() {
        assertEquals(List.of(), CriticalCities.criticalCities(4, new int[][] {{0, 1}, {1, 2}, {2, 3}, {3, 0}}));
    }

    @Test
    void separateComponents() {
        assertEquals(List.of(3), CriticalCities.criticalCities(5, new int[][] {{0, 1}, {2, 3}, {3, 4}}));
    }
}
