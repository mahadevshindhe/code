package com.trees.labs;

import java.util.ArrayDeque;
import java.util.Deque;

/** Unbalanced BST with distinct keys. Operations cost O(height): O(log n) on random input, O(n) on sorted input. */
public final class Lab02BinarySearchTree {

    private Lab02BinarySearchTree() {}

    /** Returns the root after inserting key. Inserting an existing key changes nothing. */
    public static TreeNode insert(TreeNode root, int key) {
        if (root == null) return new TreeNode(key);
        if (key < root.val) root.left = insert(root.left, key);
        else if (key > root.val) root.right = insert(root.right, key);
        return root;
    }

    /** Returns the root after deleting key, or the same tree if key is absent. */
    public static TreeNode delete(TreeNode root, int key) {
        if (root == null) return null;
        if (key < root.val) {
            root.left = delete(root.left, key);
        } else if (key > root.val) {
            root.right = delete(root.right, key);
        } else {
            if (root.left == null) return root.right;
            if (root.right == null) return root.left;
            TreeNode successor = root.right;
            while (successor.left != null) successor = successor.left;
            root.val = successor.val;
            root.right = delete(root.right, successor.val);
        }
        return root;
    }

    /** Largest key less than or equal to key, or null. Same contract as TreeSet.floor. */
    public static Integer floor(TreeNode root, int key) {
        Integer best = null;
        while (root != null) {
            if (root.val == key) return key;
            if (root.val < key) {
                best = root.val;
                root = root.right;
            } else {
                root = root.left;
            }
        }
        return best;
    }

    /** The k-th smallest key, k starting at 1. Requires 1 <= k <= size. Target: O(height + k). */
    public static int kthSmallest(TreeNode root, int k) {
        Deque<TreeNode> stack = new ArrayDeque<>();
        while (true) {
            while (root != null) {
                stack.push(root);
                root = root.left;
            }
            root = stack.pop();
            if (--k == 0) return root.val;
            root = root.right;
        }
    }

    /** True if every key respects all its ancestors, not only its parent. */
    public static boolean isValid(TreeNode root) {
        return isValid(root, Long.MIN_VALUE, Long.MAX_VALUE); // long, so Integer.MIN_VALUE is a legal key
    }

    private static boolean isValid(TreeNode node, long low, long high) {
        if (node == null) return true;
        return low < node.val && node.val < high
                && isValid(node.left, low, node.val)
                && isValid(node.right, node.val, high);
    }
}
