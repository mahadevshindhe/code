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
        Node<V> n = root;
        String rest = key;
        while (!rest.isEmpty()) {
            Node<V> child = n.children.get(rest.charAt(0));
            if (child == null) {
                n.children.put(rest.charAt(0), new Node<>(rest, value));
                return;
            }
            int shared = sharedPrefix(rest, child.label);
            if (shared < child.label.length()) split(child, shared);
            n = child;
            rest = rest.substring(shared);
        }
        n.value = value;
    }

    /** The value stored for exactly this key, or null. */
    public V get(String key) {
        Node<V> n = root;
        int i = 0;
        while (n != null && i < key.length()) {
            n = n.children.get(key.charAt(i));
            if (n != null) {
                if (!key.startsWith(n.label, i)) return null;
                i += n.label.length();
            }
        }
        return n == null ? null : n.value;
    }

    /** The value of the longest stored key that is a prefix of text, or null. */
    public V longestPrefixMatch(String text) {
        Node<V> n = root;
        V best = n.value;
        int i = 0;
        while (i < text.length()) {
            n = n.children.get(text.charAt(i));
            if (n == null || !text.startsWith(n.label, i)) break;
            i += n.label.length();
            if (n.value != null) best = n.value;
        }
        return best;
    }

    /** Turns "team" into "te" -> "am", keeping everything below. */
    private void split(Node<V> n, int at) {
        Node<V> lower = new Node<>(n.label.substring(at), n.value);
        lower.children = n.children;
        n.children = new HashMap<>();
        n.children.put(lower.label.charAt(0), lower);
        n.label = n.label.substring(0, at);
        n.value = null;
    }

    private static int sharedPrefix(String a, String b) {
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        return i;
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
