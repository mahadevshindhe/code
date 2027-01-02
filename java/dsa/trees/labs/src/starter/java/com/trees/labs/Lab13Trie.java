package com.trees.labs;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Prefix tree. Lookups cost O(length of the word), whatever the number of words stored. */
public final class Lab13Trie {

    private static final class Node {
        final TreeMap<Character, Node> children = new TreeMap<>(); // sorted, so autocomplete is alphabetical
        boolean word;
    }

    private final Node root = new Node();

    public void add(String word) {
        throw new UnsupportedOperationException("TODO");
    }

    public boolean contains(String word) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Also drops nodes that no longer lead to a word. Returns false if the word was absent. */
    public boolean remove(String word) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Up to limit words that start with prefix, in alphabetical order. Stop as soon as limit is reached. */
    public List<String> autocomplete(String prefix, int limit) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: number of nodes including the root. Used by the tests. */
    int nodeCount() {
        return nodeCount(root);
    }

    private static int nodeCount(Node n) {
        int count = 1;
        for (Node child : n.children.values()) count += nodeCount(child);
        return count;
    }
}
