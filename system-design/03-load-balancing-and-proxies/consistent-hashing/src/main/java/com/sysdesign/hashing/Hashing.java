package com.sysdesign.hashing;

import java.nio.charset.StandardCharsets;

/**
 * A 64-bit hash with good spread: FNV-1a over the UTF-8 bytes, then MurmurHash3's finalizer.
 * String.hashCode() is only 32 bits and clusters similar strings, which ruins ring balance.
 */
public final class Hashing {

    private Hashing() {
    }

    public static long hash64(String s) {
        long h = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            h ^= b;
            h *= 0x100000001b3L;
        }
        return fmix64(h);
    }

    public static long fmix64(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return h;
    }
}
