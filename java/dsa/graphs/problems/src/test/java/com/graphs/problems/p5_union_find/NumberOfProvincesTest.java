package com.graphs.problems.p5_union_find;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NumberOfProvincesTest {
    @Test
    void oneProvinceAndOneLoner() {
        assertEquals(2, NumberOfProvinces.findCircleNum(new int[][] {{1, 1, 0}, {1, 1, 0}, {0, 0, 1}}));
    }

    @Test
    void indirectConnection() {
        assertEquals(1, NumberOfProvinces.findCircleNum(new int[][] {{1, 1, 0}, {1, 1, 1}, {0, 1, 1}}));
    }

    @Test
    void allSeparate() {
        assertEquals(2, NumberOfProvinces.findCircleNum(new int[][] {{1, 0}, {0, 1}}));
    }
}
