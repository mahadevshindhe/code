package com.trees.labs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Queue;

/** Traversals without recursion, so a degenerate tree cannot overflow the call stack. All are O(n) time. */
public final class Lab01Traversals {

    private Lab01Traversals() {}

    /** Node, left, right. */
    public static List<Integer> preorder(TreeNode root) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Left, node, right. Sorted order for a BST. */
    public static List<Integer> inorder(TreeNode root) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Left, right, node. Children are always finished before their parent. */
    public static List<Integer> postorder(TreeNode root) {
        throw new UnsupportedOperationException("TODO");
    }

    /** One list per level, top to bottom. */
    public static List<List<Integer>> levelOrder(TreeNode root) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Morris inorder: O(1) extra space. It rewires the tree while running and must restore it. */
    public static List<Integer> morrisInorder(TreeNode root) {
        throw new UnsupportedOperationException("TODO");
    }
}
