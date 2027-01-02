package com.trees.labs;

import java.util.ArrayDeque;
import java.util.Deque;

/** Unbalanced BST with distinct keys. Operations cost O(height): O(log n) on random input, O(n) on sorted input. */
public final class Lab02BinarySearchTree {

    private Lab02BinarySearchTree() {}

    /** Returns the root after inserting key. Inserting an existing key changes nothing. */
    public static TreeNode insert(TreeNode root, int key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Returns the root after deleting key, or the same tree if key is absent. */
    public static TreeNode delete(TreeNode root, int key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Largest key less than or equal to key, or null. Same contract as TreeSet.floor. */
    public static Integer floor(TreeNode root, int key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** The k-th smallest key, k starting at 1. Requires 1 <= k <= size. Target: O(height + k). */
    public static int kthSmallest(TreeNode root, int k) {
        throw new UnsupportedOperationException("TODO");
    }

    /** True if every key respects all its ancestors, not only its parent. */
    public static boolean isValid(TreeNode root) {
        throw new UnsupportedOperationException("TODO");
    }
}
