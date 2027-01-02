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
        Node<T>[] parts = split(root, index);
        root = merge(merge(parts[0], new Node<>(value, random.nextInt())), parts[1]);
    }

    public void remove(int index) {
        Node<T>[] right = split(root, index + 1);
        Node<T>[] left = split(right[0], index);
        root = merge(left[0], right[1]);
    }

    /** Reverses positions from..to, both inclusive. */
    public void reverse(int from, int to) {
        Node<T>[] right = split(root, to + 1);
        Node<T>[] left = split(right[0], from);
        if (left[1] != null) left[1].reversed ^= true;
        root = merge(merge(left[0], left[1]), right[1]);
    }

    public List<T> toList() {
        List<T> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    /** Splits into the first count elements and the rest. */
    @SuppressWarnings("unchecked")
    private Node<T>[] split(Node<T> n, int count) {
        if (n == null) return new Node[2];
        push(n);
        Node<T>[] parts;
        if (size(n.left) >= count) {
            parts = split(n.left, count);
            n.left = parts[1];
            parts[1] = n;
        } else {
            parts = split(n.right, count - size(n.left) - 1);
            n.right = parts[0];
            parts[0] = n;
        }
        update(n);
        return parts;
    }

    private Node<T> merge(Node<T> a, Node<T> b) {
        if (a == null) return b;
        if (b == null) return a;
        if (a.priority > b.priority) {
            push(a);
            a.right = merge(a.right, b);
            update(a);
            return a;
        }
        push(b);
        b.left = merge(a, b.left);
        update(b);
        return b;
    }

    private void push(Node<T> n) {
        if (!n.reversed) return;
        Node<T> swap = n.left;
        n.left = n.right;
        n.right = swap;
        if (n.left != null) n.left.reversed ^= true;
        if (n.right != null) n.right.reversed ^= true;
        n.reversed = false;
    }

    private void update(Node<T> n) {
        n.size = 1 + size(n.left) + size(n.right);
    }

    private void collect(Node<T> n, List<T> out) {
        if (n == null) return;
        push(n);
        collect(n.left, out);
        out.add(n.value);
        collect(n.right, out);
    }
}
