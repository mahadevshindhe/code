package com.trees.labs;

/**
 * Self-adjusting BST: every access moves the key to the root. No balance data is stored.
 * O(log n) amortised, but a single operation can be O(n). Reads modify the tree, so they need a lock too.
 */
public final class Lab07SplayTree<K extends Comparable<K>> {

    private static final class Node<K> {
        K key;
        Node<K> left;
        Node<K> right;

        Node(K key) {
            this.key = key;
        }
    }

    private Node<K> root;

    /** Given: lets the tests see that the last key accessed is at the root. */
    K rootKey() {
        return root == null ? null : root.key;
    }

    /** Also moves key, or the last key on its search path, to the root. */
    public boolean contains(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Returns false if the key was already present. The key ends up at the root either way. */
    public boolean add(K key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Returns false if the key was absent. */
    public boolean remove(K key) {
        throw new UnsupportedOperationException("TODO");
    }
}
