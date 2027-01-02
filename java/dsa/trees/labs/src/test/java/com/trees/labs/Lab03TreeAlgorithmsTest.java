package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab03TreeAlgorithmsTest {
    @Test
    void longestPathMayAvoidTheRoot() {
        assertEquals(3, Lab03TreeAlgorithms.diameter(TreeNode.of(1, 2, 3, 4, 5)));
        assertEquals(4, Lab03TreeAlgorithms.diameter(TreeNode.of(1, 2, null, 3, 4, 5, null, null, 6)));
        assertEquals(0, Lab03TreeAlgorithms.diameter(null));
    }

    @Test
    void largestPathSum() {
        assertEquals(42, Lab03TreeAlgorithms.maxPathSum(TreeNode.of(-10, 9, 20, null, null, 15, 7)));
        assertEquals(-3, Lab03TreeAlgorithms.maxPathSum(TreeNode.of(-3)));
        assertEquals(2, Lab03TreeAlgorithms.maxPathSum(TreeNode.of(2, -1)));
    }

    @Test
    void lowestCommonAncestor() {
        TreeNode root = TreeNode.of(3, 5, 1, 6, 2, 0, 8);
        assertSame(root, Lab03TreeAlgorithms.lowestCommonAncestor(root, root.left, root.right));
        assertSame(root.left, Lab03TreeAlgorithms.lowestCommonAncestor(root, root.left.left, root.left.right));
        assertSame(root.left, Lab03TreeAlgorithms.lowestCommonAncestor(root, root.left, root.left.right));
    }

    @Test
    void serializationRoundTrip() {
        TreeNode root = TreeNode.of(1, -2, 3, null, 4, 5, null, 1);
        assertSameTree(root, Lab03TreeAlgorithms.deserialize(Lab03TreeAlgorithms.serialize(root)));
        assertNull(Lab03TreeAlgorithms.deserialize(Lab03TreeAlgorithms.serialize(null)));
    }

    @Test
    void rebuildFromTraversals() {
        TreeNode built = Lab03TreeAlgorithms.fromPreorderAndInorder(new int[] {3, 9, 20, 15, 7}, new int[] {9, 3, 15, 20, 7});
        assertSameTree(TreeNode.of(3, 9, 20, null, null, 15, 7), built);
    }

    private static void assertSameTree(TreeNode a, TreeNode b) {
        if (a == null || b == null) {
            assertSame(a, b);
            return;
        }
        assertEquals(a.val, b.val);
        assertSameTree(a.left, b.left);
        assertSameTree(a.right, b.right);
    }
}
