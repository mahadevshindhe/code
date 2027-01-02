package com.trees.labs;

/**
 * Left-leaning red-black tree (Sedgewick), a compact red-black variant that mirrors a 2-3 tree.
 * TreeMap uses the classic variant with parent pointers; the ideas are the same. All operations O(log n).
 */
public final class Lab05RedBlackTree<K extends Comparable<K>, V> {

    private static final class Node<K, V> {
        K key;
        V value;
        Node<K, V> left;
        Node<K, V> right;
        boolean red = true; // a new node joins an existing 2-3 node, so it starts red

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private Node<K, V> root;

    private static boolean red(Node<?, ?> n) {
        return n != null && n.red;
    }

    /** The value for key, or null. */
    public V get(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Adds or replaces. Values must not be null. */
    public void put(K key, V value) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Hard. Solve put first. Removing an absent key changes nothing. */
    public void remove(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: black root, no right-leaning red, no two reds in a row, equal black height. Used by the tests. */
    boolean isValid() {
        return !red(root) && blackHeight(root) >= 0;
    }

    /** Black height of the subtree, or -1 if a rule is broken. */
    private static int blackHeight(Node<?, ?> n) {
        if (n == null) return 0;
        if (red(n.right) || red(n) && red(n.left)) return -1;
        int left = blackHeight(n.left);
        if (left < 0 || left != blackHeight(n.right)) return -1;
        return left + (red(n) ? 0 : 1);
    }
}
