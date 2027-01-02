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
        Node<K, V> leaf = leafFor(key);
        int i = Collections.binarySearch(leaf.keys, key);
        return i >= 0 ? leaf.values.get(i) : null;
    }

    /** Entries with from <= key <= to, in key order. Descend once, then follow next links. */
    public Map<K, V> range(K from, K to) {
        Map<K, V> out = new LinkedHashMap<>();
        for (Node<K, V> leaf = leafFor(from); leaf != null; leaf = leaf.next) {
            for (int i = 0; i < leaf.keys.size(); i++) {
                K key = leaf.keys.get(i);
                if (key.compareTo(to) > 0) return out;
                if (key.compareTo(from) >= 0) out.put(key, leaf.values.get(i));
            }
        }
        return out;
    }

    /** Adds or replaces. */
    public void put(K key, V value) {
        put(root, key, value);
        if (root.keys.size() > maxKeys) {
            Node<K, V> old = root;
            root = new Node<>(false);
            root.children.add(old);
            splitChild(root, 0);
        }
    }

    /** Hard. Borrow from a sibling if it can spare a key, otherwise merge. Ignores an absent key. */
    public void remove(K key) {
        remove(root, key);
        if (!root.leaf && root.keys.isEmpty()) root = root.children.get(0);
    }

    private Node<K, V> leafFor(K key) {
        Node<K, V> n = root;
        while (!n.leaf) n = n.children.get(childIndex(n, key));
        return n;
    }

    private void put(Node<K, V> n, K key, V value) {
        if (!n.leaf) {
            int i = childIndex(n, key);
            put(n.children.get(i), key, value);
            if (n.children.get(i).keys.size() > maxKeys) splitChild(n, i);
            return;
        }
        int i = Collections.binarySearch(n.keys, key);
        if (i >= 0) {
            n.values.set(i, value);
        } else {
            n.keys.add(-i - 1, key);
            n.values.add(-i - 1, value);
        }
    }

    private void splitChild(Node<K, V> parent, int i) {
        Node<K, V> left = parent.children.get(i);
        Node<K, V> right = new Node<>(left.leaf);
        int mid = left.keys.size() / 2;
        K separator = left.keys.get(mid);
        if (left.leaf) {
            moveTail(left.keys, mid, right.keys); // the separator is copied up and stays in the leaf
            moveTail(left.values, mid, right.values);
            right.next = left.next;
            left.next = right;
        } else {
            moveTail(left.keys, mid + 1, right.keys);
            left.keys.remove(mid); // the separator moves up
            moveTail(left.children, mid + 1, right.children);
        }
        parent.keys.add(i, separator);
        parent.children.add(i + 1, right);
    }

    private static <T> void moveTail(List<T> from, int start, List<T> to) {
        List<T> tail = from.subList(start, from.size());
        to.addAll(tail);
        tail.clear();
    }

    private void remove(Node<K, V> n, K key) {
        if (!n.leaf) {
            int i = childIndex(n, key);
            remove(n.children.get(i), key);
            if (n.children.get(i).keys.size() < minKeys) refill(n, i);
            return;
        }
        int i = Collections.binarySearch(n.keys, key);
        if (i >= 0) {
            n.keys.remove(i);
            n.values.remove(i);
        }
    }

    private void refill(Node<K, V> parent, int i) {
        if (i > 0 && parent.children.get(i - 1).keys.size() > minKeys) {
            borrowFromLeft(parent, i);
        } else if (i + 1 < parent.children.size() && parent.children.get(i + 1).keys.size() > minKeys) {
            borrowFromRight(parent, i);
        } else {
            mergeWithNext(parent, i > 0 ? i - 1 : i);
        }
    }

    private void borrowFromLeft(Node<K, V> parent, int i) {
        Node<K, V> left = parent.children.get(i - 1);
        Node<K, V> n = parent.children.get(i);
        K moved = left.keys.remove(left.keys.size() - 1);
        if (n.leaf) {
            n.keys.add(0, moved);
            n.values.add(0, left.values.remove(left.values.size() - 1));
        } else {
            n.keys.add(0, parent.keys.get(i - 1)); // inner keys rotate through the parent
            n.children.add(0, left.children.remove(left.children.size() - 1));
        }
        parent.keys.set(i - 1, moved);
    }

    private void borrowFromRight(Node<K, V> parent, int i) {
        Node<K, V> n = parent.children.get(i);
        Node<K, V> right = parent.children.get(i + 1);
        K moved = right.keys.remove(0);
        if (n.leaf) {
            n.keys.add(moved);
            n.values.add(right.values.remove(0));
            parent.keys.set(i, right.keys.get(0));
        } else {
            n.keys.add(parent.keys.get(i));
            n.children.add(right.children.remove(0));
            parent.keys.set(i, moved);
        }
    }

    private void mergeWithNext(Node<K, V> parent, int i) {
        Node<K, V> left = parent.children.get(i);
        Node<K, V> right = parent.children.remove(i + 1);
        K separator = parent.keys.remove(i);
        if (!left.leaf) left.keys.add(separator);
        left.keys.addAll(right.keys);
        left.values.addAll(right.values);
        left.children.addAll(right.children);
        left.next = right.next;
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
