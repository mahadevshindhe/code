package com.trees.labs;

import java.util.HashMap;
import java.util.Map;

/**
 * Trie with single-child chains squeezed into one edge, so n keys need at most 2n nodes.
 * This is the structure behind IP routing tables and many HTTP routers.
 */
public final class Lab14RadixTree<V> {

    private static final class Node<V> {
        String label; // text on the edge leading to this node
        V value;      // null if no key ends here
        Map<Character, Node<V>> children = new HashMap<>(); // by the first character of the child's label

        Node(String label, V value) {
            this.label = label;
            this.value = value;
        }
    }

    private final Node<V> root = new Node<>("", null);

    /** Adds or replaces. The value must not be null. */
    public void put(String key, V value) {
        throw new UnsupportedOperationException("TODO");
    }

    /** The value stored for exactly this key, or null. */
    public V get(String key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** The value of the longest stored key that is a prefix of text, or null. */
    public V longestPrefixMatch(String text) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: number of nodes including the root. Used by the tests. */
    int nodeCount() {
        return nodeCount(root);
    }

    private static int nodeCount(Node<?> n) {
        int count = 1;
        for (Node<?> child : n.children.values()) count += nodeCount(child);
        return count;
    }
}
