package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab22PersistentSegmentTreeTest {
    @Test
    void matchesSortingEachRange() {
        Random random = new Random(1);
        for (int n = 1; n <= 30; n++) {
            int[] values = random.ints(n, -10, 10).toArray();
            Lab22PersistentSegmentTree tree = new Lab22PersistentSegmentTree(values);
            for (int from = 0; from < n; from++) {
                for (int to = from; to < n; to++) {
                    int[] range = Arrays.copyOfRange(values, from, to + 1);
                    Arrays.sort(range);
                    for (int k = 1; k <= range.length; k++) assertEquals(range[k - 1], tree.kthSmallest(from, to, k));
                }
            }
        }
    }
}
