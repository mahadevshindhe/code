package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab11SparseTableTest {
    @Test
    void matchesAScanOfEveryRange() {
        Random random = new Random(1);
        for (int n = 1; n <= 40; n++) {
            int[] values = random.ints(n, -100, 100).toArray();
            Lab11SparseTable table = new Lab11SparseTable(values);
            for (int from = 0; from < n; from++) {
                for (int to = from; to < n; to++) {
                    assertEquals(Arrays.stream(values, from, to + 1).min().getAsInt(), table.min(from, to));
                }
            }
        }
    }
}
