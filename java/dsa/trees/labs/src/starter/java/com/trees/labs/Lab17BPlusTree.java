package com.trees.labs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B+ tree map, the structure of most database indexes. Values live only in the leaves, inner keys just route, and
 * leaves are linked so a range scan walks sideways. A node has at most order children, or order-1 keys.
 */
public final class Lab17BPlusTree<K extends Comparable<K>, V> {

    private static final class Node<K, V> {
        final List<K> keys = new ArrayList<>();
        final List<Node<K, V>> children = new ArrayList<>(); // inner nodes only: one more than keys
        final List<V> values = new ArrayList<>();            // leaves only: one per key
        Node<K, V> next;                                     // leaves only
        final boolean leaf;

        Node(boolean leaf) {
            this.leaf = leaf;
        }
    }

    private final int maxKeys;
    private final int minKeys;
    private Node<K, V> root = new Node<>(true);

    /** order is at least 3. Real databases reach several hundred. */
    public Lab17BPlusTree(int order) {
        if (order < 3) throw new IllegalArgumentException("order must be at least 3");
        maxKeys = order - 1;
        minKeys = maxKeys / 2;
    }

    /** Given: the child to follow. Keys equal to a separator are in the child on its right. */
    private static <K extends Comparable<K>> int childIndex(Node<K, ?> n, K key) {
        int i = Collections.binarySearch(n.keys, key);
        return i >= 0 ? i + 1 : -i - 1;
    }

    /** The value for key, or null. */
    public V get(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Entries with from <= key <= to, in key order. Descend once, then follow next links. */
    public Map<K, V> range(K from, K to) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Adds or replaces. */
    public void put(K key, V value) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Hard. Borrow from a sibling if it can spare a key, otherwise merge. Ignores an absent key. */
    public void remove(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: checks node sizes, child counts and equal leaf depth. Used by the tests. */
    boolean isValid() {
        int levels = 1;
        for (Node<K, V> n = root; !n.leaf; n = n.children.get(0)) levels++;
        return isValid(root, levels);
    }

    private boolean isValid(Node<K, V> n, int levels) {
        if (n.keys.size() > maxKeys || n != root && n.keys.size() < minKeys) return false;
        if (n.leaf) return levels == 1 && n.values.size() == n.keys.size();
        if (n.children.size() != n.keys.size() + 1) return false;
        for (Node<K, V> child : n.children) if (!isValid(child, levels - 1)) return false;
        return true;
    }
}
