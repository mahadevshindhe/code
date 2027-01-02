package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab16BTreeTest {
    @Test
    void behavesLikeTreeSetAndKeepsTheRules() {
        for (int t : new int[] {2, 3, 8}) {
            Random random = new Random(t);
            TreeSet<Integer> expected = new TreeSet<>();
            Lab16BTree<Integer> tree = new Lab16BTree<>(t);
            for (int i = 0; i < 2_000; i++) {
                int key = random.nextInt(1_500);
                assertEquals(expected.add(key), tree.add(key));
                assertTrue(tree.isValid());
                int probe = random.nextInt(1_500);
                assertEquals(expected.contains(probe), tree.contains(probe));
            }
            assertEquals(new ArrayList<>(expected), tree.toList());
        }
    }

    @Test
    void wideNodesKeepTheTreeVeryShallow() {
        Lab16BTree<Integer> tree = new Lab16BTree<>(100);
        for (int i = 0; i < 200_000; i++) tree.add(i);
        assertTrue(tree.height() <= 3, "height " + tree.height());
    }
}
