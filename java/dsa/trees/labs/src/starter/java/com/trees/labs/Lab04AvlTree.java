package com.trees.labs;

/** AVL tree that also stores subtree sizes, which gives rank and select (an order-statistic tree). All O(log n). */
public final class Lab04AvlTree<K extends Comparable<K>> {

    private static final class Node<K> {
        K key;
        Node<K> left;
        Node<K> right;
        int height = 1;
        int size = 1;

        Node(K key) {
            this.key = key;
        }
    }

    private Node<K> root;

    public int size() {
        return size(root);
    }

    public int height() {
        return height(root);
    }

    private static int height(Node<?> n) {
        return n == null ? 0 : n.height;
    }

    private static int size(Node<?> n) {
        return n == null ? 0 : n.size;
    }

    public boolean contains(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Adding an existing key changes nothing. */
    public void add(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Removing an absent key changes nothing. */
    public void remove(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** How many keys are strictly smaller than key. The key itself need not be present. */
    public int rank(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** The key with the given rank. Requires 0 <= rank < size. */
    public K select(int rank) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: checks the AVL balance rule and the stored heights and sizes. Used by the tests. */
    boolean isValid() {
        return isValid(root);
    }

    private static boolean isValid(Node<?> n) {
        return n == null
                || Math.abs(height(n.left) - height(n.right)) <= 1
                && n.height == 1 + Math.max(height(n.left), height(n.right))
                && n.size == 1 + size(n.left) + size(n.right)
                && isValid(n.left)
                && isValid(n.right);
    }
}
