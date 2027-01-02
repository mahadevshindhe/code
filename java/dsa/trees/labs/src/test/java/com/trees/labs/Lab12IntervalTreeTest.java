package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import com.trees.labs.Lab12IntervalTree.Interval;
import org.junit.jupiter.api.Test;

class Lab12IntervalTreeTest {
    @Test
    void touchingEndsOverlap() {
        Lab12IntervalTree tree = new Lab12IntervalTree(List.of(new Interval(9, 10), new Interval(1, 3), new Interval(5, 8)));
        assertEquals(List.of(new Interval(1, 3), new Interval(5, 8)), tree.overlapping(3, 5));
        assertEquals(List.of(), tree.overlapping(4, 4));
        assertEquals(List.of(), new Lab12IntervalTree(List.of()).overlapping(0, 9));
    }

    @Test
    void matchesAFullScan() {
        Random random = new Random(1);
        for (int round = 0; round < 300; round++) {
            List<Interval> all = new ArrayList<>();
            for (int i = random.nextInt(60); i > 0; i--) {
                int start = random.nextInt(100);
                all.add(new Interval(start, start + random.nextInt(20)));
            }
            int from = random.nextInt(110);
            int to = from + random.nextInt(15);
            Comparator<Interval> byBoth = Comparator.comparingInt(Interval::start).thenComparingInt(Interval::end);
            List<Interval> expected = all.stream().filter(i -> i.start() <= to && i.end() >= from).sorted(byBoth).toList();
            List<Interval> actual = new Lab12IntervalTree(all).overlapping(from, to);
            assertEquals(expected.stream().map(Interval::start).toList(), actual.stream().map(Interval::start).toList());
            assertEquals(expected, actual.stream().sorted(byBoth).toList());
        }
    }
}
