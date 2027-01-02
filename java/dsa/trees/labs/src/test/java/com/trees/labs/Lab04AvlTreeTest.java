package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab04AvlTreeTest {
    @Test
    void behavesLikeTreeSetAndStaysBalanced() {
        Random random = new Random(1);
        TreeSet<Integer> expected = new TreeSet<>();
        Lab04AvlTree<Integer> tree = new Lab04AvlTree<>();
        for (int i = 0; i < 5_000; i++) {
            int key = random.nextInt(400);
            if (random.nextInt(5) < 3) {
                tree.add(key);
                expected.add(key);
            } else {
                tree.remove(key);
                expected.remove(key);
            }
            int probe = random.nextInt(420) - 10;
            assertTrue(tree.isValid());
            assertEquals(expected.size(), tree.size());
            assertEquals(expected.contains(probe), tree.contains(probe));
            assertEquals(expected.headSet(probe).size(), tree.rank(probe));
        }
        int rank = 0;
        for (int key : expected) assertEquals(key, tree.select(rank++));
    }

    @Test
    void sortedInputStaysShallow() {
        Lab04AvlTree<Integer> tree = new Lab04AvlTree<>();
        for (int i = 0; i < 100_000; i++) tree.add(i);
        assertTrue(tree.height() <= 24, "height " + tree.height()); // 1.44 * log2(100,000)
    }
}
