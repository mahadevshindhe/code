package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab05RedBlackTreeTest {
    @Test
    void putBehavesLikeTreeMapAndKeepsTheRules() {
        Random random = new Random(1);
        Map<Integer, Integer> expected = new TreeMap<>();
        Lab05RedBlackTree<Integer, Integer> tree = new Lab05RedBlackTree<>();
        for (int i = 0; i < 3_000; i++) {
            int key = random.nextInt(1_000);
            tree.put(key, i);
            expected.put(key, i);
            assertTrue(tree.isValid());
        }
        for (int key = 0; key < 1_000; key++) assertEquals(expected.get(key), tree.get(key));
    }

    @Test
    void mixedPutsAndRemoves() {
        Random random = new Random(2);
        Map<Integer, Integer> expected = new TreeMap<>();
        Lab05RedBlackTree<Integer, Integer> tree = new Lab05RedBlackTree<>();
        for (int i = 0; i < 10_000; i++) {
            int key = random.nextInt(200);
            if (random.nextBoolean()) {
                tree.put(key, i);
                expected.put(key, i);
            } else {
                tree.remove(key);
                expected.remove(key);
            }
            assertTrue(tree.isValid());
            int probe = random.nextInt(200);
            assertEquals(expected.get(probe), tree.get(probe));
        }
        for (int key = 0; key < 200; key++) {
            tree.remove(key);
            assertTrue(tree.isValid());
            assertNull(tree.get(key));
        }
    }
}
