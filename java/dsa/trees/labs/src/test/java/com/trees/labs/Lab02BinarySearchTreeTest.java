package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab02BinarySearchTreeTest {
    @Test
    void behavesLikeTreeSet() {
        Random random = new Random(1);
        TreeSet<Integer> expected = new TreeSet<>();
        TreeNode root = null;
        for (int i = 0; i < 3_000; i++) {
            int key = random.nextInt(200);
            if (random.nextInt(5) < 3) {
                root = Lab02BinarySearchTree.insert(root, key);
                expected.add(key);
            } else {
                root = Lab02BinarySearchTree.delete(root, key);
                expected.remove(key);
            }
            int probe = random.nextInt(220) - 10;
            assertEquals(expected.floor(probe), Lab02BinarySearchTree.floor(root, probe));
            assertTrue(Lab02BinarySearchTree.isValid(root));
        }
        int k = 1;
        for (int key : expected) assertEquals(key, Lab02BinarySearchTree.kthSmallest(root, k++));
    }

    @Test
    void validityLooksAtAllAncestors() {
        assertFalse(Lab02BinarySearchTree.isValid(TreeNode.of(5, 1, 7, null, null, 4, 8))); // 4 is right of 5
        assertFalse(Lab02BinarySearchTree.isValid(TreeNode.of(2, 2)));
        assertTrue(Lab02BinarySearchTree.isValid(TreeNode.of(Integer.MIN_VALUE, null, Integer.MAX_VALUE)));
    }
}
