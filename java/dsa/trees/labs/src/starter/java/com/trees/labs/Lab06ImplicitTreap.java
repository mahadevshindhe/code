package com.trees.labs;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A list stored as a treap whose "key" is the position, computed from subtree sizes.
 * Insert, remove and even reversing a whole range take O(log n) expected. Build everything from split and merge.
 */
public final class Lab06ImplicitTreap<T> {

    private static final class Node<T> {
        final T value;
        final int priority;
        Node<T> left;
        Node<T> right;
        int size = 1;
        boolean reversed; // pending: this subtree still has to be mirrored

        Node(T value, int priority) {
            this.value = value;
            this.priority = priority;
        }
    }

    private final Random random = new Random();
    private Node<T> root;

    public int size() {
        return size(root);
    }

    private static int size(Node<?> n) {
        return n == null ? 0 : n.size;
    }

    /** Inserts before index. Requires 0 <= index <= size. */
    public void add(int index, T value) {
        throw new UnsupportedOperationException("TODO");
    }

    public void remove(int index) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Reverses positions from..to, both inclusive. */
    public void reverse(int from, int to) {
        throw new UnsupportedOperationException("TODO");
    }

    public List<T> toList() {
        throw new UnsupportedOperationException("TODO");
    }
}
