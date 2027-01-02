package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab01TraversalsTest {
    //        1
    //      2   3
    //     4 5   6
    private final TreeNode root = TreeNode.of(1, 2, 3, 4, 5, null, 6);

    @Test
    void visitsInTheRightOrder() {
        assertEquals(List.of(1, 2, 4, 5, 3, 6), Lab01Traversals.preorder(root));
        assertEquals(List.of(4, 2, 5, 1, 3, 6), Lab01Traversals.inorder(root));
        assertEquals(List.of(4, 5, 2, 6, 3, 1), Lab01Traversals.postorder(root));
        assertEquals(List.of(List.of(1), List.of(2, 3), List.of(4, 5, 6)), Lab01Traversals.levelOrder(root));
    }

    @Test
    void morrisGivesInorderAndRestoresTheTree() {
        assertEquals(List.of(4, 2, 5, 1, 3, 6), Lab01Traversals.morrisInorder(root));
        assertEquals(List.of(4, 2, 5, 1, 3, 6), Lab01Traversals.inorder(root));
    }

    @Test
    void emptyTree() {
        assertEquals(List.of(), Lab01Traversals.preorder(null));
        assertEquals(List.of(), Lab01Traversals.inorder(null));
        assertEquals(List.of(), Lab01Traversals.postorder(null));
        assertEquals(List.of(), Lab01Traversals.levelOrder(null));
        assertEquals(List.of(), Lab01Traversals.morrisInorder(null));
    }

    @Test
    void aChainOfAMillionNodesDoesNotOverflowTheStack() {
        TreeNode chain = null;
        for (int i = 0; i < 1_000_000; i++) {
            TreeNode parent = new TreeNode(i);
            parent.left = chain;
            chain = parent;
        }
        assertEquals(1_000_000, Lab01Traversals.preorder(chain).size());
        assertEquals(1_000_000, Lab01Traversals.inorder(chain).size());
        assertEquals(1_000_000, Lab01Traversals.postorder(chain).size());
        assertEquals(1_000_000, Lab01Traversals.morrisInorder(chain).size());
    }
}
