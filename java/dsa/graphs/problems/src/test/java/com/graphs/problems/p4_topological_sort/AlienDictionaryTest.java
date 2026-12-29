package com.graphs.problems.p4_topological_sort;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AlienDictionaryTest {
    @Test
    void recoversAUniqueOrder() {
        assertEquals("wertf", AlienDictionary.alienOrder(new String[] {"wrt", "wrf", "er", "ett", "rftt"}));
    }

    @Test
    void contradiction() {
        assertEquals("", AlienDictionary.alienOrder(new String[] {"z", "x", "z"}));
    }

    @Test
    void longerWordBeforeItsPrefix() {
        assertEquals("", AlienDictionary.alienOrder(new String[] {"abc", "ab"}));
    }

    @Test
    void unconstrainedLettersAreIncluded() {
        String order = AlienDictionary.alienOrder(new String[] {"ab", "ac"});
        assertEquals(3, order.length());
        assertTrue(order.contains("a"));
        assertTrue(order.indexOf('b') >= 0 && order.indexOf('b') < order.indexOf('c'), order);
    }
}
