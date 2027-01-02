package com.trees.labs;

import java.util.ArrayDeque;
import java.util.Queue;

/** Plain binary tree node shared by labs 01 to 03. Nothing to implement here. */
public final class TreeNode {

    public int val;
    public TreeNode left;
    public TreeNode right;

    public TreeNode(int val) {
        this.val = val;
    }

    /** Builds a tree from level order, with null for a missing child: of(1, 2, 3, null, 4). */
    public static TreeNode of(Integer... values) {
        if (values.length == 0 || values[0] == null) return null;
        TreeNode root = new TreeNode(values[0]);
        Queue<TreeNode> parents = new ArrayDeque<>();
        parents.add(root);
        for (int i = 1; i < values.length; i += 2) {
            TreeNode parent = parents.remove();
            if (values[i] != null) parents.add(parent.left = new TreeNode(values[i]));
            if (i + 1 < values.length && values[i + 1] != null) parents.add(parent.right = new TreeNode(values[i + 1]));
        }
        return root;
    }
}
