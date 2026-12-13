package com.sysdesign.hashing;

/**
 * Jump consistent hash (Lamping and Veach, Google 2014): no memory, perfect balance, minimal movement,
 * but buckets are numbered 0..n-1 and you can only add or remove the last one. Suits sharded storage
 * where shards are numbered, not caches whose arbitrary members come and go.
 */
public final class JumpHash {

    private JumpHash() {
    }

    public static int bucket(long key, int buckets) {
        long b = -1;
        long j = 0;
        while (j < buckets) {
            b = j;
            key = key * 2862933555777941757L + 1;
            j = (long) ((b + 1) * ((double) (1L << 31) / (double) ((key >>> 33) + 1)));
        }
        return (int) b;
    }
}
