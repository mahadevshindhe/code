package com.trees.labs;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** The "return one thing, record another" recursion behind most tree questions. */
public final class Lab03TreeAlgorithms {

    private Lab03TreeAlgorithms() {}

    /** Number of edges on the longest path between any two nodes. Target: O(n), one pass. */
    public static int diameter(TreeNode root) {
        int[] best = {0};
        height(root, best);
        return best[0];
    }

    private static int height(TreeNode node, int[] best) {
        if (node == null) return 0;
        int left = height(node.left, best);
        int right = height(node.right, best);
        best[0] = Math.max(best[0], left + right); // path bending here
        return 1 + Math.max(left, right);          // path a parent can extend
    }

    /** Largest sum along any non-empty path. Values may be negative. Requires a non-empty tree. */
    public static int maxPathSum(TreeNode root) {
        int[] best = {Integer.MIN_VALUE};
        downwardSum(root, best);
        return best[0];
    }

    private static int downwardSum(TreeNode node, int[] best) {
        if (node == null) return 0;
        int left = Math.max(0, downwardSum(node.left, best)); // drop a branch that only hurts
        int right = Math.max(0, downwardSum(node.right, best));
        best[0] = Math.max(best[0], node.val + left + right);
        return node.val + Math.max(left, right);
    }

    /** Lowest common ancestor of two nodes that are both in the tree. No parent pointers. */
    public static TreeNode lowestCommonAncestor(TreeNode root, TreeNode a, TreeNode b) {
        if (root == null || root == a || root == b) return root;
        TreeNode left = lowestCommonAncestor(root.left, a, b);
        TreeNode right = lowestCommonAncestor(root.right, a, b);
        if (left != null && right != null) return root;
        return left != null ? left : right;
    }

    /** Any text format that deserialize can read back exactly. */
    public static String serialize(TreeNode root) {
        StringBuilder out = new StringBuilder();
        write(root, out);
        return out.toString();
    }

    public static TreeNode deserialize(String text) {
        return read(List.of(text.split(",")).iterator());
    }

    private static void write(TreeNode node, StringBuilder out) {
        if (node == null) {
            out.append("#,"); // null markers make preorder alone unambiguous
            return;
        }
        out.append(node.val).append(',');
        write(node.left, out);
        write(node.right, out);
    }

    private static TreeNode read(Iterator<String> tokens) {
        String token = tokens.next();
        if (token.equals("#")) return null;
        TreeNode node = new TreeNode(Integer.parseInt(token));
        node.left = read(tokens);
        node.right = read(tokens);
        return node;
    }

    /** Rebuilds a tree with distinct values from two traversals. Target: O(n). */
    public static TreeNode fromPreorderAndInorder(int[] preorder, int[] inorder) {
        Map<Integer, Integer> position = new HashMap<>();
        for (int i = 0; i < inorder.length; i++) position.put(inorder[i], i);
        return build(preorder, new int[] {0}, 0, inorder.length - 1, position);
    }

    private static TreeNode build(int[] preorder, int[] next, int low, int high, Map<Integer, Integer> position) {
        if (low > high) return null;
        TreeNode node = new TreeNode(preorder[next[0]++]);
        int split = position.get(node.val);
        node.left = build(preorder, next, low, split - 1, position); // left first: preorder lists it first
        node.right = build(preorder, next, split + 1, high, position);
        return node;
    }
}
