package com.graphs.problems.p1_traversal;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class PacificAtlanticTest {
    @Test
    void findsCellsReachingBothOceans() {
        int[][] heights = {{1, 2, 2, 3, 5}, {3, 2, 3, 4, 4}, {2, 4, 5, 3, 1}, {6, 7, 1, 4, 5}, {5, 1, 1, 2, 4}};
        assertEquals(
                Set.of(List.of(0, 4), List.of(1, 3), List.of(1, 4), List.of(2, 2), List.of(3, 0), List.of(3, 1), List.of(4, 0)),
                new HashSet<>(PacificAtlantic.pacificAtlantic(heights)));
    }

    @Test
    void singleCellTouchesBoth() {
        assertEquals(List.of(List.of(0, 0)), PacificAtlantic.pacificAtlantic(new int[][] {{1}}));
    }
}
