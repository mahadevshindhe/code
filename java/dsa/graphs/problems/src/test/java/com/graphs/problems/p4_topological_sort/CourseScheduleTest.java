package com.graphs.problems.p4_topological_sort;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CourseScheduleTest {
    @Test
    void simpleChain() {
        assertTrue(CourseSchedule.canFinish(2, new int[][] {{1, 0}}));
    }

    @Test
    void mutualPrerequisites() {
        assertFalse(CourseSchedule.canFinish(2, new int[][] {{1, 0}, {0, 1}}));
    }

    @Test
    void diamondIsFine() {
        assertTrue(CourseSchedule.canFinish(4, new int[][] {{1, 0}, {2, 0}, {3, 1}, {3, 2}}));
    }

    @Test
    void cycleAwayFromTheStart() {
        assertFalse(CourseSchedule.canFinish(4, new int[][] {{1, 0}, {2, 1}, {3, 2}, {1, 3}}));
    }
}
