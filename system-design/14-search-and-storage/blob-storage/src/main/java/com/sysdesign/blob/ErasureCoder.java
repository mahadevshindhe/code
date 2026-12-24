package com.sysdesign.blob;

import java.util.Arrays;

/**
 * Splits an object into k data fragments plus one XOR parity fragment. Any single lost fragment can be
 * rebuilt from the others, for 1/k extra storage instead of the 200% extra of three full copies.
 * shortcut: XOR survives one loss; object stores use Reed-Solomon (k data + m parity) to survive m.
 */
public final class ErasureCoder {

    private ErasureCoder() {
    }

    public static byte[][] encode(byte[] data, int k) {
        int size = Math.ceilDiv(data.length, k);
        byte[][] fragments = new byte[k + 1][];
        byte[] padded = Arrays.copyOf(data, size * k);
        for (int i = 0; i < k; i++) {
            fragments[i] = Arrays.copyOfRange(padded, i * size, (i + 1) * size);
        }
        fragments[k] = xorAllExcept(fragments, k, size);
        return fragments;
    }

    /** @param fragments as returned by encode, with lost ones set to null */
    public static byte[] decode(byte[][] fragments, int originalLength) {
        int k = fragments.length - 1;
        int size = Math.ceilDiv(originalLength, k);
        byte[][] all = fragments.clone();
        int lost = -1;
        for (int i = 0; i <= k; i++) {
            if (all[i] == null) {
                if (lost >= 0) {
                    throw new IllegalStateException("data loss: more than one fragment is missing");
                }
                lost = i;
            }
        }
        if (lost >= 0) {
            all[lost] = xorAllExcept(all, lost, size);
        }
        byte[] out = new byte[size * k];
        for (int i = 0; i < k; i++) {
            System.arraycopy(all[i], 0, out, i * size, size);
        }
        return Arrays.copyOf(out, originalLength);
    }

    private static byte[] xorAllExcept(byte[][] fragments, int skip, int size) {
        byte[] result = new byte[size];
        for (int i = 0; i < fragments.length; i++) {
            if (i != skip) {
                for (int b = 0; b < size; b++) {
                    result[b] ^= fragments[i][b];
                }
            }
        }
        return result;
    }
}
