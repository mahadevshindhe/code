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
        Node<K> n = root;
        while (true) {
            int i = Collections.binarySearch(n.keys, key);
            if (i >= 0) return true;
            if (n.leaf()) return false;
            n = n.children.get(-i - 1);
        }
    }

    /** Splits full nodes on the way down, so one pass is enough. Returns false if the key was present. */
    public boolean add(K key) {
        if (contains(key)) return false;
        if (root.keys.size() == 2 * t - 1) {
            Node<K> old = root;
            root = new Node<>();
            root.children.add(old);
            splitChild(root, 0); // the only way a B-tree grows taller
        }
        Node<K> n = root;
        while (!n.leaf()) {
            int i = -Collections.binarySearch(n.keys, key) - 1;
            if (n.children.get(i).keys.size() == 2 * t - 1) {
                splitChild(n, i);
                if (key.compareTo(n.keys.get(i)) > 0) i++;
            }
            n = n.children.get(i);
        }
        n.keys.add(-Collections.binarySearch(n.keys, key) - 1, key);
        return true;
    }

    /** Moves the middle key of a full child up into the parent. */
    private void splitChild(Node<K> parent, int i) {
        Node<K> left = parent.children.get(i);
        Node<K> right = new Node<>();
        List<K> upperKeys = left.keys.subList(t, 2 * t - 1);
        right.keys.addAll(upperKeys);
        upperKeys.clear();
        parent.keys.add(i, left.keys.remove(t - 1));
        if (!left.leaf()) {
            List<Node<K>> upperChildren = left.children.subList(t, 2 * t);
            right.children.addAll(upperChildren);
            upperChildren.clear();
        }
        parent.children.add(i + 1, right);
    }

    /** All keys in ascending order. */
    public List<K> toList() {
        List<K> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    private void collect(Node<K> n, List<K> out) {
        for (int i = 0; i < n.keys.size(); i++) {
            if (!n.leaf()) collect(n.children.get(i), out);
            out.add(n.keys.get(i));
        }
        if (!n.leaf()) collect(n.children.get(n.keys.size()), out);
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
