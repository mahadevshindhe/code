package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab18LsmTreeTest {
    @Test
    void aDeleteHidesOlderRuns() {
        Lab18LsmTree tree = new Lab18LsmTree(100, 5);
        tree.put("a", "1");
        tree.flush();
        tree.delete("a");
        tree.flush();
        assertNull(tree.get("a"));
        assertEquals(Map.of(), tree.scan("a", "z"));
        assertEquals(2, tree.runCount());
        assertEquals(2, tree.storedEntries()); // the old value and the tombstone both take space

        tree.compact();
        assertNull(tree.get("a"));
        assertEquals(0, tree.storedEntries());
    }

    @Test
    void behavesLikeTreeMap() {
        Random random = new Random(1);
        TreeMap<String, String> expected = new TreeMap<>();
        Lab18LsmTree tree = new Lab18LsmTree(16, 3);
        for (int i = 0; i < 10_000; i++) {
            String key = "k" + random.nextInt(200);
            if (random.nextInt(3) > 0) {
                tree.put(key, "v" + i);
                expected.put(key, "v" + i);
            } else {
                tree.delete(key);
                expected.remove(key);
            }
            String probe = "k" + random.nextInt(200);
            assertEquals(expected.get(probe), tree.get(probe));
            assertTrue(tree.runCount() <= 3);
            if (i % 50 == 0) assertEquals(expected.subMap("k1", true, "k5", true), tree.scan("k1", "k5"));
        }
    }
}
