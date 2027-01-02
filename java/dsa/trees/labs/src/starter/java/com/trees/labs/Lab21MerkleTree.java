package com.trees.labs;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Hash tree: one root hash commits to all blocks. Proves one block belongs with O(log n) hashes, and finds the blocks
 * that differ between two replicas without comparing them all.
 */
public final class Lab21MerkleTree {

    /** A sibling hash on the way to the root. left means the sibling is the left operand. */
    public record Step(byte[] hash, boolean left) {}

    private final List<byte[][]> levels = new ArrayList<>(); // levels.get(0) holds the leaf hashes, the last one the root

    /** A node without a sibling moves up unchanged. Requires at least one block. */
    public Lab21MerkleTree(List<String> blocks) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given. The prefixes 0 and 1 stop an attacker from passing off an inner node as a leaf. */
    static byte[] leafHash(String block) {
        return sha256((byte) 0, block.getBytes(StandardCharsets.UTF_8));
    }

    /** Given. */
    static byte[] nodeHash(byte[] left, byte[] right) {
        return sha256((byte) 1, left, right);
    }

    private static byte[] sha256(byte prefix, byte[]... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(prefix);
            for (byte[] part : parts) digest.update(part);
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every JDK provides SHA-256", e);
        }
    }

    public byte[] root() {
        throw new UnsupportedOperationException("TODO");
    }

    /** The sibling hashes from leaf to root, skipping levels where the node had no sibling. */
    public List<Step> proof(int index) {
        throw new UnsupportedOperationException("TODO");
    }

    /** True if block, combined with the proof, produces root. Needs no access to the tree. */
    public static boolean verify(byte[] root, String block, List<Step> proof) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Indexes of blocks that differ. Both trees must have the same number of blocks. Skip subtrees with equal hashes. */
    public List<Integer> differences(Lab21MerkleTree other) {
        throw new UnsupportedOperationException("TODO");
    }
}
