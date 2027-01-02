package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab25CentroidDecompositionTest {
    @Test
    void matchesEveryPair() {
        Random random = new Random(1);
        for (int n = 1; n <= 60; n++) {
            RandomTree tree = new RandomTree(random, n);
            int[] depth = new int[n]; // weighted distance from the root
            for (int[] e : tree.edges) depth[e[1]] = depth[e[0]] + e[2];
            int limit = random.nextInt(60);
            long expected = 0;
            for (int a = 0; a < n; a++) {
                for (int b = a + 1; b < n; b++) {
                    if (depth[a] + depth[b] - 2 * depth[tree.lca(a, b)] <= limit) expected++;
                }
            }
            assertEquals(expected, Lab25CentroidDecomposition.pairsWithin(n, tree.edges, limit));
        }
    }

    @Test
    void longChain() {
        // On a chain, n - d pairs are exactly d apart.
        assertEquals(99_999 + 99_998, Lab25CentroidDecomposition.pairsWithin(100_000, RandomTree.chain(100_000), 2));
    }
}
