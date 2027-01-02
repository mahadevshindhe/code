package com.trees.labs;

/**
 * Left-leaning red-black tree (Sedgewick), a compact red-black variant that mirrors a 2-3 tree.
 * TreeMap uses the classic variant with parent pointers; the ideas are the same. All operations O(log n).
 */
public final class Lab05RedBlackTree<K extends Comparable<K>, V> {

    private static final class Node<K, V> {
        K key;
        V value;
        Node<K, V> left;
        Node<K, V> right;
        boolean red = true; // a new node joins an existing 2-3 node, so it starts red

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private Node<K, V> root;

    private static boolean red(Node<?, ?> n) {
        return n != null && n.red;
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

    /** Adds or replaces. Values must not be null. */
    public void put(K key, V value) {
        root = put(root, key, value);
        root.red = false;
    }

    /** Hard. Solve put first. Removing an absent key changes nothing. */
    public void remove(K key) {
        if (get(key) == null) return;
        if (!red(root.left) && !red(root.right)) root.red = true;
        root = remove(root, key);
        if (root != null) root.red = false;
    }

    private Node<K, V> put(Node<K, V> n, K key, V value) {
        if (n == null) return new Node<>(key, value);
        int c = key.compareTo(n.key);
        if (c < 0) n.left = put(n.left, key, value);
        else if (c > 0) n.right = put(n.right, key, value);
        else n.value = value;
        return fixUp(n);
    }

    /** On the way down we keep the current node or its child red, so the node we unlink is never black. */
    private Node<K, V> remove(Node<K, V> n, K key) {
        if (key.compareTo(n.key) < 0) {
            if (!red(n.left) && !red(n.left.left)) n = moveRedLeft(n);
            n.left = remove(n.left, key);
        } else {
            if (red(n.left)) n = rotateRight(n);
            if (key.compareTo(n.key) == 0 && n.right == null) return null;
            if (!red(n.right) && !red(n.right.left)) n = moveRedRight(n);
            if (key.compareTo(n.key) == 0) {
                Node<K, V> successor = n.right;
                while (successor.left != null) successor = successor.left;
                n.key = successor.key;
                n.value = successor.value;
                n.right = removeMin(n.right);
            } else {
                n.right = remove(n.right, key);
            }
        }
        return fixUp(n);
    }

    private Node<K, V> removeMin(Node<K, V> n) {
        if (n.left == null) return null;
        if (!red(n.left) && !red(n.left.left)) n = moveRedLeft(n);
        n.left = removeMin(n.left);
        return fixUp(n);
    }

    private Node<K, V> moveRedLeft(Node<K, V> n) {
        flipColours(n);
        if (red(n.right.left)) { // the sibling can spare a key
            n.right = rotateRight(n.right);
            n = rotateLeft(n);
            flipColours(n);
        }
        return n;
    }

    private Node<K, V> moveRedRight(Node<K, V> n) {
        flipColours(n);
        if (red(n.left.left)) {
            n = rotateRight(n);
            flipColours(n);
        }
        return n;
    }

    private Node<K, V> fixUp(Node<K, V> n) {
        if (red(n.right) && !red(n.left)) n = rotateLeft(n);
        if (red(n.left) && red(n.left.left)) n = rotateRight(n);
        if (red(n.left) && red(n.right)) flipColours(n);
        return n;
    }

    private Node<K, V> rotateLeft(Node<K, V> n) {
        Node<K, V> top = n.right;
        n.right = top.left;
        top.left = n;
        top.red = n.red;
        n.red = true;
        return top;
    }

    private Node<K, V> rotateRight(Node<K, V> n) {
        Node<K, V> top = n.left;
        n.left = top.right;
        top.right = n;
        top.red = n.red;
        n.red = true;
        return top;
    }

    private void flipColours(Node<K, V> n) {
        n.red = !n.red;
        n.left.red = !n.left.red;
        n.right.red = !n.right.red;
    }

    /** Given: black root, no right-leaning red, no two reds in a row, equal black height. Used by the tests. */
    boolean isValid() {
        return !red(root) && blackHeight(root) >= 0;
    }

    /** Black height of the subtree, or -1 if a rule is broken. */
    private static int blackHeight(Node<?, ?> n) {
        if (n == null) return 0;
        if (red(n.right) || red(n) && red(n.left)) return -1;
        int left = blackHeight(n.left);
        if (left < 0 || left != blackHeight(n.right)) return -1;
        return left + (red(n) ? 0 : 1);
    }
}
