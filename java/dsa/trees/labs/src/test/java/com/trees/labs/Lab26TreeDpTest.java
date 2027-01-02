package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab26TreeDpTest {
    @Test
    void maxIndependentSetMatchesTryingEverySubset() {
        Random random = new Random(1);
        for (int round = 0; round < 100; round++) {
            RandomTree tree = new RandomTree(random, 1 + random.nextInt(11));
            long[] weights = random.longs(tree.n, -5, 20).toArray();
            long best = 0;
            subsets:
            for (int chosen = 0; chosen < 1 << tree.n; chosen++) {
                for (int[] e : tree.edges) if ((chosen >> e[0] & chosen >> e[1] & 1) == 1) continue subsets;
                long total = 0;
                for (int v = 0; v < tree.n; v++) if ((chosen >> v & 1) == 1) total += weights[v];
                best = Math.max(best, total);
            }
            assertEquals(best, Lab26TreeDp.maxIndependentSet(tree.edges, weights));
        }
    }

    @Test
    void reRootingMatchesEveryRootSeparately() {
        Random random = new Random(2);
        for (int n = 1; n <= 50; n++) {
            RandomTree tree = new RandomTree(random, n);
            long[] sums = new long[n];
            int[] heights = new int[n];
            for (int a = 0; a < n; a++) {
                for (int b = 0; b < n; b++) {
                    sums[a] += tree.distance(a, b);
                    heights[a] = Math.max(heights[a], tree.distance(a, b));
                }
            }
            assertArrayEquals(sums, Lab26TreeDp.sumOfDistances(n, tree.edges));
            assertArrayEquals(heights, Lab26TreeDp.heightFromEveryRoot(n, tree.edges));
        }
    }
}
