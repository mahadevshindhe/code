package com.trees.labs;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Sorted linked lists stacked in levels. Random heights replace rotations. O(log n) expected.
 * ConcurrentSkipListMap uses this idea because an update only touches neighbouring links.
 */
public final class Lab08SkipList<K extends Comparable<K>> {

    private static final int MAX_LEVEL = 24;

    private static final class Node<K> {
        final K key;
        final Node<K>[] next;

        @SuppressWarnings("unchecked")
        Node(K key, int levels) {
            this.key = key;
            this.next = new Node[levels];
        }
    }

    private final Node<K> head = new Node<>(null, MAX_LEVEL);
    private final Random random = new Random();

    public boolean contains(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Smallest key greater than or equal to key, or null. */
    public K ceiling(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Returns false if the key was already present. */
    public boolean add(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Returns false if the key was absent. */
    public boolean remove(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** All keys in ascending order. */
    public List<K> toList() {
        throw new UnsupportedOperationException("TODO");
    }
}
