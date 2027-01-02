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
        if (root == null) return false;
        root = splay(root, key);
        return root.key.compareTo(key) == 0;
    }

    /** Returns false if the key was already present. The key ends up at the root either way. */
    public boolean add(K key) {
        if (contains(key)) return false;
        Node<K> added = new Node<>(key);
        if (root != null) { // root is now a neighbour of key in sorted order
            if (key.compareTo(root.key) < 0) {
                added.right = root;
                added.left = root.left;
                root.left = null;
            } else {
                added.left = root;
                added.right = root.right;
                root.right = null;
            }
        }
        root = added;
        return true;
    }

    /** Returns false if the key was absent. */
    public boolean remove(K key) {
        if (!contains(key)) return false;
        if (root.left == null) {
            root = root.right;
        } else {
            Node<K> right = root.right;
            root = splay(root.left, key); // every key on the left is smaller, so the maximum comes up
            root.right = right;
        }
        return true;
    }

    /** Top-down splay: builds a tree of smaller keys and a tree of larger keys, then joins them. No recursion. */
    private Node<K> splay(Node<K> t, K key) {
        Node<K> header = new Node<>(null);
        Node<K> smaller = header; // grows along its right edge
        Node<K> larger = header;  // grows along its left edge
        while (true) {
            int c = key.compareTo(t.key);
            if (c < 0) {
                if (t.left == null) break;
                if (key.compareTo(t.left.key) < 0) { // zig-zig: rotate first, this is what halves long paths
                    Node<K> child = t.left;
                    t.left = child.right;
                    child.right = t;
                    t = child;
                    if (t.left == null) break;
                }
                larger.left = t;
                larger = t;
                t = t.left;
            } else if (c > 0) {
                if (t.right == null) break;
                if (key.compareTo(t.right.key) > 0) {
                    Node<K> child = t.right;
                    t.right = child.left;
                    child.left = t;
                    t = child;
                    if (t.right == null) break;
                }
                smaller.right = t;
                smaller = t;
                t = t.right;
            } else {
                break;
            }
        }
        smaller.right = t.left;
        larger.left = t.right;
        t.left = header.right;
        t.right = header.left;
        return t;
    }
}
