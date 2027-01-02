package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab13TrieTest {
    @Test
    void autocompleteIsAlphabeticalAndLimited() {
        Lab13Trie trie = new Lab13Trie();
        for (String word : List.of("tea", "ten", "team", "to", "inn", "te")) trie.add(word);
        assertEquals(List.of("te", "tea", "team"), trie.autocomplete("te", 3));
        assertEquals(List.of("inn"), trie.autocomplete("i", 10));
        assertEquals(List.of(), trie.autocomplete("x", 10));
        assertFalse(trie.contains("i"));
    }

    @Test
    void removePrunesOnlyWhatIsUnused() {
        Lab13Trie trie = new Lab13Trie();
        trie.add("team");
        trie.add("tea");
        assertFalse(trie.remove("te"));
        assertTrue(trie.remove("team"));
        assertTrue(trie.contains("tea"));
        assertEquals(4, trie.nodeCount()); // root, t, e, a
        assertTrue(trie.remove("tea"));
        assertEquals(1, trie.nodeCount());
    }

    @Test
    void behavesLikeTreeSet() {
        Random random = new Random(1);
        TreeSet<String> expected = new TreeSet<>();
        Lab13Trie trie = new Lab13Trie();
        for (int i = 0; i < 5_000; i++) {
            String word = randomWord(random);
            if (random.nextBoolean()) {
                trie.add(word);
                expected.add(word);
            } else {
                assertEquals(expected.remove(word), trie.remove(word));
            }
            String prefix = randomWord(random);
            assertEquals(expected.contains(prefix), trie.contains(prefix));
            assertEquals(expected.stream().filter(w -> w.startsWith(prefix)).limit(5).toList(), trie.autocomplete(prefix, 5));
        }
    }

    private static String randomWord(Random random) {
        StringBuilder word = new StringBuilder();
        for (int i = random.nextInt(6); i > 0; i--) word.append((char) ('a' + random.nextInt(3)));
        return word.toString();
    }
}
