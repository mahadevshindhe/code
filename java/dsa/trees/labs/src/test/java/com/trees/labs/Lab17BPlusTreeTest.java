package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab17BPlusTreeTest {
    @Test
    void putGetAndRange() {
        run(false);
    }

    @Test
    void withRemoves() {
        run(true);
    }

    private static void run(boolean withRemoves) {
        for (int order : new int[] {3, 4, 5, 16}) {
            Random random = new Random(order);
            TreeMap<Integer, Integer> expected = new TreeMap<>();
            Lab17BPlusTree<Integer, Integer> tree = new Lab17BPlusTree<>(order);
            for (int i = 0; i < 5_000; i++) {
                int key = random.nextInt(300);
                if (withRemoves && random.nextBoolean()) {
                    tree.remove(key);
                    expected.remove(key);
                } else {
                    tree.put(key, i);
                    expected.put(key, i);
                }
                assertTrue(tree.isValid());
                int from = random.nextInt(320) - 10;
                int to = from + random.nextInt(50);
                assertEquals(expected.get(from), tree.get(from));
                // Compare as lists, because Map.equals ignores the order.
                assertEquals(new ArrayList<>(expected.subMap(from, true, to, true).entrySet()),
                        new ArrayList<>(tree.range(from, to).entrySet()));
            }
            if (!withRemoves) continue;
            for (int key = 0; key < 300; key++) {
                tree.remove(key);
                assertTrue(tree.isValid());
            }
            assertEquals(Map.of(), tree.range(0, 300));
        }
    }
}
