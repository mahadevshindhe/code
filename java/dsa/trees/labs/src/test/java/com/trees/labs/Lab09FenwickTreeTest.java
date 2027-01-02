package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab09FenwickTreeTest {
    @Test
    void matchesAPlainArray() {
        Random random = new Random(1);
        for (int n = 1; n <= 70; n++) {
            long[] values = random.longs(n, 0, 10).toArray();
            Lab09FenwickTree tree = new Lab09FenwickTree(values);
            for (int i = 0; i < 100; i++) {
                int index = random.nextInt(n);
                int delta = random.nextInt(5);
                values[index] += delta;
                tree.add(index, delta);

                int from = random.nextInt(n);
                int to = from + random.nextInt(n - from);
                assertEquals(Arrays.stream(values, from, to + 1).sum(), tree.rangeSum(from, to));

                long target = 1 + random.nextInt(10 * n);
                int expected = 0;
                long sum = values[0];
                while (sum < target && ++expected < n) sum += values[expected];
                assertEquals(expected, tree.lowerBound(target));
            }
        }
    }
}
