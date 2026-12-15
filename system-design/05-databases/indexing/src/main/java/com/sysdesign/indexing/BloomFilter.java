package com.sysdesign.indexing;

import java.util.BitSet;

/**
 * Bloom filter: "definitely not here" or "maybe here". LSM trees keep one per SSTable so a point read
 * skips files that cannot hold the key. Sized from the expected entries and target false-positive rate.
 */
public final class BloomFilter {

    private final BitSet bits;
    private final int m;
    private final int k;

    public BloomFilter(int expectedEntries, double falsePositiveRate) {
        int n = Math.max(1, expectedEntries);
        m = Math.max(64, (int) Math.ceil(-n * Math.log(falsePositiveRate) / (Math.log(2) * Math.log(2))));
        k = Math.max(1, (int) Math.round((double) m / n * Math.log(2)));
        bits = new BitSet(m);
    }

    public void add(String key) {
        int h1 = fmix(key.hashCode());
        int h2 = fmix(h1 ^ 0x9E3779B9) | 1;
        for (int i = 0; i < k; i++) {
            bits.set(Math.floorMod(h1 + i * h2, m));
        }
    }

    public boolean mightContain(String key) {
        int h1 = fmix(key.hashCode());
        int h2 = fmix(h1 ^ 0x9E3779B9) | 1;
        for (int i = 0; i < k; i++) {
            if (!bits.get(Math.floorMod(h1 + i * h2, m))) {
                return false;
            }
        }
        return true;
    }

    public int bitCount() {
        return m;
    }

    public int hashCount() {
        return k;
    }

    /** MurmurHash3 finalizer: spreads String.hashCode's weak low bits. */
    private static int fmix(int h) {
        h ^= h >>> 16;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        h *= 0xC2B2AE35;
        h ^= h >>> 16;
        return h;
    }
}
