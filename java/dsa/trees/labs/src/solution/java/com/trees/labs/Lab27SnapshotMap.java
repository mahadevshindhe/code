package com.trees.labs;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Concurrent sorted map built on an immutable treap. Writers copy one path and swap the root with compare-and-set;
 * readers never lock, and a snapshot is a single read of the root. This is copy-on-write for trees.
 */
public final class Lab27SnapshotMap<K extends Comparable<K>, V> {

    private record Node<K, V>(K key, V value, int priority, Node<K, V> left, Node<K, V> right) {
        Node<K, V> withLeft(Node<K, V> newLeft) {
            return new Node<>(key, value, priority, newLeft, right);
        }

        Node<K, V> withRight(Node<K, V> newRight) {
            return new Node<>(key, value, priority, left, newRight);
        }
    }

    /** A frozen view that later writes cannot change. */
    public static final class Snapshot<K extends Comparable<K>, V> {
        private final Node<K, V> root;

        private Snapshot(Node<K, V> root) {
            this.root = root;
        }

        /** The value for key, or null. */
        public V get(K key) {
            Node<K, V> n = root;
            while (n != null) {
                int c = key.compareTo(n.key);
                if (c == 0) return n.value;
                n = c < 0 ? n.left : n.right;
            }
            return null;
        }

        /** Keys in ascending order. */
        public List<K> keys() {
            List<K> out = new ArrayList<>();
            collect(root, out);
            return out;
        }

        private void collect(Node<K, V> n, List<K> out) {
            if (n == null) return;
            collect(n.left, out);
            out.add(n.key);
            collect(n.right, out);
        }
    }

    private final AtomicReference<Node<K, V>> root = new AtomicReference<>();

    /** Target: O(1). */
    public Snapshot<K, V> snapshot() {
        return new Snapshot<>(root.get());
    }

    public V get(K key) {
        return snapshot().get(key);
    }

    /** Adds or replaces. Safe to call from many threads: no update may be lost. */
    public void put(K key, V value) {
        int priority = ThreadLocalRandom.current().nextInt();
        root.updateAndGet(n -> put(n, key, value, priority)); // retries if another writer won the race
    }

    /** Ignores an absent key. */
    public void remove(K key) {
        root.updateAndGet(n -> remove(n, key));
    }

    private Node<K, V> put(Node<K, V> n, K key, V value, int priority) {
        if (n == null) return new Node<>(key, value, priority, null, null);
        int c = key.compareTo(n.key);
        if (c == 0) return new Node<>(key, value, n.priority, n.left, n.right);
        if (c < 0) {
            Node<K, V> left = put(n.left, key, value, priority);
            return left.priority > n.priority ? left.withRight(n.withLeft(left.right)) : n.withLeft(left);
        }
        Node<K, V> right = put(n.right, key, value, priority);
        return right.priority > n.priority ? right.withLeft(n.withRight(right.left)) : n.withRight(right);
    }

    private Node<K, V> remove(Node<K, V> n, K key) {
        if (n == null) return null;
        int c = key.compareTo(n.key);
        if (c == 0) return merge(n.left, n.right);
        return c < 0 ? n.withLeft(remove(n.left, key)) : n.withRight(remove(n.right, key));
    }

    /** Every key in a is smaller than every key in b. */
    private Node<K, V> merge(Node<K, V> a, Node<K, V> b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.priority > b.priority ? a.withRight(merge(a.right, b)) : b.withLeft(merge(a, b.left));
    }
}
