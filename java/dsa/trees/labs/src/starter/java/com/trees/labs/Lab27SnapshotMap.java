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
            throw new UnsupportedOperationException("TODO");
        }

        /** Keys in ascending order. */
        public List<K> keys() {
            throw new UnsupportedOperationException("TODO");
        }
    }

    private final AtomicReference<Node<K, V>> root = new AtomicReference<>();

    /** Target: O(1). */
    public Snapshot<K, V> snapshot() {
        throw new UnsupportedOperationException("TODO");
    }

    public V get(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Adds or replaces. Safe to call from many threads: no update may be lost. */
    public void put(K key, V value) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Ignores an absent key. */
    public void remove(K key) {
        throw new UnsupportedOperationException("TODO");
    }
}
