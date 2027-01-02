package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab14RadixTreeTest {
    @Test
    void routesByLongestPrefix() {
        Lab14RadixTree<String> routes = new Lab14RadixTree<>();
        routes.put("/api/", "api");
        routes.put("/api/orders", "orders");
        routes.put("/apidocs", "docs");
        assertEquals("orders", routes.longestPrefixMatch("/api/orders/42"));
        assertEquals("api", routes.longestPrefixMatch("/api/users"));
        assertEquals("docs", routes.longestPrefixMatch("/apidocs"));
        assertNull(routes.longestPrefixMatch("/health"));
        assertNull(routes.get("/api"));
    }

    @Test
    void chainsAreCompressed() {
        Lab14RadixTree<Integer> tree = new Lab14RadixTree<>();
        tree.put("international", 1);
        assertEquals(2, tree.nodeCount());
        tree.put("internet", 2);
        assertEquals(4, tree.nodeCount()); // root, intern, ational, et
    }

    @Test
    void matchesAHashMap() {
        Random random = new Random(1);
        Map<String, Integer> expected = new HashMap<>();
        Lab14RadixTree<Integer> tree = new Lab14RadixTree<>();
        for (int i = 0; i < 2_000; i++) {
            String key = randomText(random, 8);
            tree.put(key, i);
            expected.put(key, i);
            assertTrue(tree.nodeCount() <= 2 * expected.size() + 1);
            String text = randomText(random, 12);
            assertEquals(expected.get(text), tree.get(text));
            Integer longest = null;
            for (int end = 0; end <= text.length(); end++) longest = expected.getOrDefault(text.substring(0, end), longest);
            assertEquals(longest, tree.longestPrefixMatch(text));
        }
    }

    private static String randomText(Random random, int maxLength) {
        StringBuilder text = new StringBuilder();
        for (int i = random.nextInt(maxLength + 1); i > 0; i--) text.append((char) ('a' + random.nextInt(2)));
        return text.toString();
    }
}
