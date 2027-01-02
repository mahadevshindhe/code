package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab15SuffixArrayTest {
    @Test
    void banana() {
        Lab15SuffixArray array = new Lab15SuffixArray("banana");
        assertArrayEquals(new int[] {5, 3, 1, 0, 4, 2}, array.suffixes());
        assertEquals("ana", array.longestRepeated());
        assertEquals(15, array.distinctSubstrings());
        assertTrue(array.contains("nan"));
        assertFalse(array.contains("nab"));
        assertFalse(array.contains("bananas"));
    }

    @Test
    void matchesBruteForce() {
        Random random = new Random(1);
        for (int round = 0; round < 300; round++) {
            StringBuilder builder = new StringBuilder();
            for (int i = random.nextInt(25); i > 0; i--) builder.append((char) ('a' + random.nextInt(2)));
            String text = builder.toString();
            Lab15SuffixArray array = new Lab15SuffixArray(text);

            Set<String> substrings = new HashSet<>();
            int longestRepeated = 0;
            for (int i = 0; i < text.length(); i++) {
                for (int j = i + 1; j <= text.length(); j++) {
                    if (!substrings.add(text.substring(i, j))) longestRepeated = Math.max(longestRepeated, j - i);
                }
            }
            assertEquals(substrings.size(), array.distinctSubstrings());
            assertEquals(longestRepeated, array.longestRepeated().length());
            String pattern = Integer.toBinaryString(random.nextInt(64)).replace('0', 'a').replace('1', 'b');
            assertEquals(text.contains(pattern), array.contains(pattern));
        }
    }
}
