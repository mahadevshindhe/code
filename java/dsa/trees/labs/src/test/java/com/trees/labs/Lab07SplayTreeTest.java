package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab07SplayTreeTest {
    @Test
    void behavesLikeTreeSet() {
        Random random = new Random(1);
        Set<Integer> expected = new TreeSet<>();
        Lab07SplayTree<Integer> tree = new Lab07SplayTree<>();
        for (int i = 0; i < 20_000; i++) {
            int key = random.nextInt(300);
            switch (random.nextInt(3)) {
                case 0 -> assertEquals(expected.add(key), tree.add(key));
                case 1 -> assertEquals(expected.remove(key), tree.remove(key));
                default -> assertEquals(expected.contains(key), tree.contains(key));
            }
        }
    }

    @Test
    void accessMovesTheKeyToTheRoot() {
        Lab07SplayTree<Integer> tree = new Lab07SplayTree<>();
        for (int i = 0; i < 200_000; i++) tree.add(i); // one long chain: recursion would overflow
        assertTrue(tree.contains(0));
        assertEquals(0, tree.rootKey());
        assertTrue(tree.contains(77_777));
        assertEquals(77_777, tree.rootKey());
    }
}
