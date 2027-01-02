package com.trees.labs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * B-tree set. Every node except the root holds t-1 to 2t-1 keys, and all leaves are at the same depth.
 * One node is meant to fill one disk page, so the height is the number of page reads.
 */
public final class Lab16BTree<K extends Comparable<K>> {

    private static final class Node<K> {
        final List<K> keys = new ArrayList<>();
        final List<Node<K>> children = new ArrayList<>(); // empty for a leaf

        boolean leaf() {
            return children.isEmpty();
        }
    }

    private final int t;
    private Node<K> root = new Node<>();

    /** t is the minimum degree, at least 2. */
    public Lab16BTree(int t) {
        if (t < 2) throw new IllegalArgumentException("t must be at least 2");
        this.t = t;
    }

    public int height() {
        int height = 1;
        for (Node<K> n = root; !n.leaf(); n = n.children.get(0)) height++;
        return height;
    }

    public boolean contains(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Splits full nodes on the way down, so one pass is enough. Returns false if the key was present. */
    public boolean add(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** All keys in ascending order. */
    public List<K> toList() {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: checks node sizes, child counts and equal leaf depth. Used by the tests. */
    boolean isValid() {
        return isValid(root, height());
    }

    private boolean isValid(Node<K> n, int levels) {
        if (n.keys.size() > 2 * t - 1 || n != root && n.keys.size() < t - 1) return false;
        if (n.leaf()) return levels == 1;
        if (n.children.size() != n.keys.size() + 1) return false;
        for (Node<K> child : n.children) if (!isValid(child, levels - 1)) return false;
        return true;
    }
}
