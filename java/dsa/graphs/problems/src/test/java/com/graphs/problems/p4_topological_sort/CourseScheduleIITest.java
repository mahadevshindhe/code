package com.graphs.problems.p4_topological_sort;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class CourseScheduleIITest {
    @Test
    void ordersEveryCourseAfterItsPrerequisites() {
        int[][] prerequisites = {{1, 0}, {2, 0}, {3, 1}, {3, 2}};
        List<Integer> order = Arrays.stream(CourseScheduleII.findOrder(4, prerequisites)).boxed().toList();
        assertEquals(Set.of(0, 1, 2, 3), new HashSet<>(order));
        assertEquals(4, order.size());
        for (int[] p : prerequisites) assertTrue(order.indexOf(p[1]) < order.indexOf(p[0]), order.toString());
    }

    @Test
    void cycleGivesEmptyArray() {
        assertArrayEquals(new int[0], CourseScheduleII.findOrder(2, new int[][] {{1, 0}, {0, 1}}));
    }

    @Test
    void independentCoursesAreIncluded() {
        assertEquals(3, CourseScheduleII.findOrder(3, new int[][] {}).length);
    }
}
