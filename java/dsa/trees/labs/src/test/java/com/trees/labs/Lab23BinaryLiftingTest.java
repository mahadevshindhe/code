package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab23BinaryLiftingTest {
    @Test
    void matchesWalkingUp() {
        Random random = new Random(1);
        for (int n = 1; n <= 40; n++) {
            RandomTree tree = new RandomTree(random, n);
            Lab23BinaryLifting lifting = new Lab23BinaryLifting(n, tree.edges);
            for (int a = 0; a < n; a++) {
                for (int b = 0; b < n; b++) {
                    assertEquals(tree.lca(a, b), lifting.lca(a, b));
                    assertEquals(tree.distance(a, b), lifting.distance(a, b));
                }
                int expected = a;
                for (int steps = 0; steps <= n; steps++) {
                    assertEquals(expected, lifting.ancestor(a, steps));
                    if (expected >= 0) expected = tree.parent[expected];
                }
            }
        }
    }
}
