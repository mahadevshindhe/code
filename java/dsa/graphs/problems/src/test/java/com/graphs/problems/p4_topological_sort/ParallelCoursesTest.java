package com.graphs.problems.p4_topological_sort;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ParallelCoursesTest {
    @Test
    void coursesShareASemester() {
        assertEquals(2, ParallelCourses.minimumSemesters(3, new int[][] {{1, 3}, {2, 3}}));
    }

    @Test
    void longestChainDecides() {
        assertEquals(3, ParallelCourses.minimumSemesters(4, new int[][] {{1, 2}, {2, 3}, {1, 3}, {1, 4}}));
    }

    @Test
    void cycleIsImpossible() {
        assertEquals(-1, ParallelCourses.minimumSemesters(3, new int[][] {{1, 2}, {2, 3}, {3, 1}}));
    }
}
