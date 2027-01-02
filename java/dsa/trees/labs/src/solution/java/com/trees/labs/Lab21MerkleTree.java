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
        if (blocks.isEmpty()) throw new IllegalArgumentException("at least one block is required");
        byte[][] level = blocks.stream().map(Lab21MerkleTree::leafHash).toArray(byte[][]::new);
        levels.add(level);
        while (level.length > 1) {
            byte[][] above = new byte[(level.length + 1) / 2][];
            for (int i = 0; i < above.length; i++) {
                above[i] = 2 * i + 1 < level.length ? nodeHash(level[2 * i], level[2 * i + 1]) : level[2 * i];
            }
            levels.add(above);
            level = above;
        }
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
        return levels.get(levels.size() - 1)[0].clone();
    }

    /** The sibling hashes from leaf to root, skipping levels where the node had no sibling. */
    public List<Step> proof(int index) {
        List<Step> steps = new ArrayList<>();
        for (byte[][] level : levels) {
            int sibling = index ^ 1;
            if (sibling < level.length) steps.add(new Step(level[sibling], sibling < index));
            index /= 2;
        }
        return steps;
    }

    /** True if block, combined with the proof, produces root. Needs no access to the tree. */
    public static boolean verify(byte[] root, String block, List<Step> proof) {
        byte[] hash = leafHash(block);
        for (Step step : proof) hash = step.left() ? nodeHash(step.hash(), hash) : nodeHash(hash, step.hash());
        return MessageDigest.isEqual(hash, root);
    }

    /** Indexes of blocks that differ. Both trees must have the same number of blocks. Skip subtrees with equal hashes. */
    public List<Integer> differences(Lab21MerkleTree other) {
        if (levels.get(0).length != other.levels.get(0).length) throw new IllegalArgumentException("sizes differ");
        List<Integer> out = new ArrayList<>();
        compare(other, levels.size() - 1, 0, out);
        return out;
    }

    private void compare(Lab21MerkleTree other, int level, int i, List<Integer> out) {
        if (i >= levels.get(level).length || Arrays.equals(levels.get(level)[i], other.levels.get(level)[i])) return;
        if (level == 0) {
            out.add(i);
            return;
        }
        compare(other, level - 1, 2 * i, out);
        compare(other, level - 1, 2 * i + 1, out);
    }
}
