package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab24HeavyLightTest {
    @Test
    void matchesWalkingThePath() {
        Random random = new Random(1);
        for (int n = 1; n <= 50; n++) {
            RandomTree tree = new RandomTree(random, n);
            long[] values = random.longs(n, -20, 20).toArray();
            Lab24HeavyLight hld = new Lab24HeavyLight(n, tree.edges, values);
            for (int i = 0; i < 200; i++) {
                int changed = random.nextInt(n);
                values[changed] = random.nextInt(40) - 20;
                hld.set(changed, values[changed]);

                int a = random.nextInt(n);
                int b = random.nextInt(n);
                int meet = tree.lca(a, b);
                long path = values[meet];
                for (int v = a; v != meet; v = tree.parent[v]) path += values[v];
                for (int v = b; v != meet; v = tree.parent[v]) path += values[v];
                assertEquals(path, hld.pathSum(a, b));

                long subtree = 0;
                for (int v = 0; v < n; v++) if (tree.isAncestor(a, v)) subtree += values[v];
                assertEquals(subtree, hld.subtreeSum(a));
            }
        }
    }
}
