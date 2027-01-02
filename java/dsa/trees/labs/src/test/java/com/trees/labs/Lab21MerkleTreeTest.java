package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab21MerkleTreeTest {
    private static List<String> blocks(int n) {
        List<String> blocks = new ArrayList<>();
        for (int i = 0; i < n; i++) blocks.add("block " + i);
        return blocks;
    }

    @Test
    void rootIsBuiltFromTheGivenHashes() {
        byte[] ab = Lab21MerkleTree.nodeHash(Lab21MerkleTree.leafHash("a"), Lab21MerkleTree.leafHash("b"));
        byte[] expected = Lab21MerkleTree.nodeHash(ab, Lab21MerkleTree.leafHash("c")); // c has no sibling and moves up
        assertArrayEquals(expected, new Lab21MerkleTree(List.of("a", "b", "c")).root());
    }

    @Test
    void everyProofVerifiesAndForgeriesDoNot() {
        for (int n = 1; n <= 20; n++) {
            Lab21MerkleTree tree = new Lab21MerkleTree(blocks(n));
            for (int i = 0; i < n; i++) {
                List<Lab21MerkleTree.Step> proof = tree.proof(i);
                assertTrue(proof.size() <= 5);
                assertTrue(Lab21MerkleTree.verify(tree.root(), "block " + i, proof));
                assertFalse(Lab21MerkleTree.verify(tree.root(), "forged", proof));
            }
        }
    }

    @Test
    void duplicatingTheLastBlockChangesTheRoot() {
        assertFalse(Arrays.equals(
                new Lab21MerkleTree(List.of("a", "b", "c")).root(),
                new Lab21MerkleTree(List.of("a", "b", "c", "c")).root()));
    }

    @Test
    void findsChangedBlocks() {
        List<String> changed = blocks(13);
        changed.set(2, "x");
        changed.set(12, "y");
        Lab21MerkleTree tree = new Lab21MerkleTree(blocks(13));
        assertEquals(List.of(2, 12), tree.differences(new Lab21MerkleTree(changed)));
        assertEquals(List.of(), tree.differences(new Lab21MerkleTree(blocks(13))));
    }
}
