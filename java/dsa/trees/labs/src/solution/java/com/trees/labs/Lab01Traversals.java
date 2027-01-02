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
        List<Integer> out = new ArrayList<>();
        Deque<TreeNode> stack = new ArrayDeque<>();
        if (root != null) stack.push(root);
        while (!stack.isEmpty()) {
            TreeNode node = stack.pop();
            out.add(node.val);
            if (node.right != null) stack.push(node.right); // right first, so left pops first
            if (node.left != null) stack.push(node.left);
        }
        return out;
    }

    /** Left, node, right. Sorted order for a BST. */
    public static List<Integer> inorder(TreeNode root) {
        List<Integer> out = new ArrayList<>();
        Deque<TreeNode> stack = new ArrayDeque<>();
        TreeNode node = root;
        while (node != null || !stack.isEmpty()) {
            while (node != null) {
                stack.push(node);
                node = node.left;
            }
            node = stack.pop();
            out.add(node.val);
            node = node.right;
        }
        return out;
    }

    /** Left, right, node. Children are always finished before their parent. */
    public static List<Integer> postorder(TreeNode root) {
        List<Integer> out = new ArrayList<>();
        Deque<TreeNode> stack = new ArrayDeque<>();
        if (root != null) stack.push(root);
        while (!stack.isEmpty()) { // produces node, right, left: postorder backwards
            TreeNode node = stack.pop();
            out.add(node.val);
            if (node.left != null) stack.push(node.left);
            if (node.right != null) stack.push(node.right);
        }
        Collections.reverse(out);
        return out;
    }

    /** One list per level, top to bottom. */
    public static List<List<Integer>> levelOrder(TreeNode root) {
        List<List<Integer>> levels = new ArrayList<>();
        Queue<TreeNode> queue = new ArrayDeque<>();
        if (root != null) queue.add(root);
        while (!queue.isEmpty()) {
            List<Integer> level = new ArrayList<>();
            for (int k = queue.size(); k > 0; k--) {
                TreeNode node = queue.remove();
                level.add(node.val);
                if (node.left != null) queue.add(node.left);
                if (node.right != null) queue.add(node.right);
            }
            levels.add(level);
        }
        return levels;
    }

    /** Morris inorder: O(1) extra space. It rewires the tree while running and must restore it. */
    public static List<Integer> morrisInorder(TreeNode root) {
        List<Integer> out = new ArrayList<>();
        TreeNode node = root;
        while (node != null) {
            if (node.left == null) {
                out.add(node.val);
                node = node.right;
                continue;
            }
            TreeNode predecessor = node.left;
            while (predecessor.right != null && predecessor.right != node) predecessor = predecessor.right;
            if (predecessor.right == null) {
                predecessor.right = node; // thread back to here, then go left
                node = node.left;
            } else {
                predecessor.right = null; // second visit: the left side is done, remove the thread
                out.add(node.val);
                node = node.right;
            }
        }
        return out;
    }
}
