package com.graphs.labs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class Lab05UnionFindTest {
    @Test
    void mergesSetsAndDetectsCycles() {
        Lab05UnionFind sets = new Lab05UnionFind(5);
        assertTrue(sets.union(0, 1));
        assertTrue(sets.union(1, 2));
        assertFalse(sets.union(0, 2), "already connected, so this edge closes a cycle");
        assertTrue(sets.connected(0, 2));
        assertFalse(sets.connected(0, 4));
        assertEquals(3, sets.components());
        assertEquals(3, sets.sizeOf(2));
    }
}
