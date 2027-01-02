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
        return key.equals(ceiling(key));
    }

    /** Smallest key greater than or equal to key, or null. */
    public K ceiling(K key) {
        Node<K> after = predecessors(key)[0].next[0];
        return after == null ? null : after.key;
    }

    /** Returns false if the key was already present. */
    public boolean add(K key) {
        Node<K>[] before = predecessors(key);
        Node<K> after = before[0].next[0];
        if (after != null && after.key.compareTo(key) == 0) return false;
        int levels = 1;
        while (levels < MAX_LEVEL && random.nextBoolean()) levels++;
        Node<K> added = new Node<>(key, levels);
        for (int i = 0; i < levels; i++) {
            added.next[i] = before[i].next[i];
            before[i].next[i] = added;
        }
        return true;
    }

    /** Returns false if the key was absent. */
    public boolean remove(K key) {
        Node<K>[] before = predecessors(key);
        Node<K> target = before[0].next[0];
        if (target == null || target.key.compareTo(key) != 0) return false;
        for (int i = 0; i < target.next.length; i++) before[i].next[i] = target.next[i];
        return true;
    }

    /** All keys in ascending order. */
    public List<K> toList() {
        List<K> out = new ArrayList<>();
        for (Node<K> n = head.next[0]; n != null; n = n.next[0]) out.add(n.key);
        return out;
    }

    /** For each level, the last node whose key is smaller than key. */
    private Node<K>[] predecessors(K key) {
        @SuppressWarnings("unchecked")
        Node<K>[] before = new Node[MAX_LEVEL];
        Node<K> n = head;
        for (int i = MAX_LEVEL - 1; i >= 0; i--) {
            while (n.next[i] != null && n.next[i].key.compareTo(key) < 0) n = n.next[i];
            before[i] = n;
        }
        return before;
    }
}
