package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab10LazySegmentTreeTest {
    @Test
    void matchesAPlainArray() {
        Random random = new Random(1);
        for (int n = 1; n <= 60; n++) {
            long[] values = random.longs(n, -50, 50).toArray();
            Lab10LazySegmentTree tree = new Lab10LazySegmentTree(values);
            for (int i = 0; i < 200; i++) {
                int from = random.nextInt(n);
                int to = from + random.nextInt(n - from);
                if (random.nextBoolean()) {
                    int delta = random.nextInt(21) - 10;
                    tree.add(from, to, delta);
                    for (int j = from; j <= to; j++) values[j] += delta;
                } else {
                    assertEquals(Arrays.stream(values, from, to + 1).sum(), tree.sum(from, to));
                    assertEquals(Arrays.stream(values, from, to + 1).min().getAsLong(), tree.min(from, to));
                }
            }
        }
    }
}
