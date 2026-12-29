package com.graphs.problems.p3_cycles_bipartite;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PossibleBipartitionTest {
    @Test
    void twoGroupsWork() {
        assertTrue(PossibleBipartition.possibleBipartition(4, new int[][] {{1, 2}, {1, 3}, {2, 4}}));
    }

    @Test
    void mutualDislikeOfThree() {
        assertFalse(PossibleBipartition.possibleBipartition(3, new int[][] {{1, 2}, {1, 3}, {2, 3}}));
    }

    @Test
    void nobodyDislikesAnyone() {
        assertTrue(PossibleBipartition.possibleBipartition(3, new int[][] {}));
    }
}
