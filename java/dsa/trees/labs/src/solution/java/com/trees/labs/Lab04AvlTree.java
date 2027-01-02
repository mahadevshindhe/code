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
        Node<K> n = root;
        while (n != null) {
            int c = key.compareTo(n.key);
            if (c == 0) return true;
            n = c < 0 ? n.left : n.right;
        }
        return false;
    }

    /** Adding an existing key changes nothing. */
    public void add(K key) {
        root = add(root, key);
    }

    /** Removing an absent key changes nothing. */
    public void remove(K key) {
        root = remove(root, key);
    }

    /** How many keys are strictly smaller than key. The key itself need not be present. */
    public int rank(K key) {
        int rank = 0;
        Node<K> n = root;
        while (n != null) {
            if (key.compareTo(n.key) <= 0) {
                n = n.left;
            } else {
                rank += size(n.left) + 1;
                n = n.right;
            }
        }
        return rank;
    }

    /** The key with the given rank. Requires 0 <= rank < size. */
    public K select(int rank) {
        Node<K> n = root;
        while (true) {
            int left = size(n.left);
            if (rank == left) return n.key;
            if (rank < left) {
                n = n.left;
            } else {
                rank -= left + 1;
                n = n.right;
            }
        }
    }

    private Node<K> add(Node<K> n, K key) {
        if (n == null) return new Node<>(key);
        int c = key.compareTo(n.key);
        if (c < 0) n.left = add(n.left, key);
        else if (c > 0) n.right = add(n.right, key);
        return rebalance(n);
    }

    private Node<K> remove(Node<K> n, K key) {
        if (n == null) return null;
        int c = key.compareTo(n.key);
        if (c < 0) {
            n.left = remove(n.left, key);
        } else if (c > 0) {
            n.right = remove(n.right, key);
        } else {
            if (n.left == null) return n.right;
            if (n.right == null) return n.left;
            Node<K> successor = n.right;
            while (successor.left != null) successor = successor.left;
            n.key = successor.key;
            n.right = remove(n.right, successor.key);
        }
        return rebalance(n);
    }

    private static <K> Node<K> rebalance(Node<K> n) {
        update(n);
        int balance = height(n.left) - height(n.right);
        if (balance > 1) {
            if (height(n.left.left) < height(n.left.right)) n.left = rotateLeft(n.left); // left-right case
            return rotateRight(n);
        }
        if (balance < -1) {
            if (height(n.right.right) < height(n.right.left)) n.right = rotateRight(n.right); // right-left case
            return rotateLeft(n);
        }
        return n;
    }

    private static <K> Node<K> rotateRight(Node<K> n) {
        Node<K> top = n.left;
        n.left = top.right;
        top.right = n;
        update(n); // n is now the child, so update it first
        update(top);
        return top;
    }

    private static <K> Node<K> rotateLeft(Node<K> n) {
        Node<K> top = n.right;
        n.right = top.left;
        top.left = n;
        update(n);
        update(top);
        return top;
    }

    private static void update(Node<?> n) {
        n.height = 1 + Math.max(height(n.left), height(n.right));
        n.size = 1 + size(n.left) + size(n.right);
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
