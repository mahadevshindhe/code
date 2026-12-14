package com.sysdesign.eviction;

import java.util.Arrays;
import java.util.Random;

/** Synthetic access traces: each int is a key id. */
public final class Traces {

    private Traces() {
    }

    /** Skewed popularity, as in most real workloads: key 0 is the hottest. */
    public static int[] zipf(int keys, double s, int length, long seed) {
        double[] cdf = new double[keys];
        double sum = 0;
        for (int i = 0; i < keys; i++) {
            sum += 1 / Math.pow(i + 1, s);
            cdf[i] = sum;
        }
        Random rnd = new Random(seed);
        int[] trace = new int[length];
        for (int i = 0; i < length; i++) {
            int idx = Arrays.binarySearch(cdf, rnd.nextDouble() * sum);
            trace[i] = idx >= 0 ? idx : Math.min(-idx - 1, keys - 1);
        }
        return trace;
    }

    /** A Zipf trace with a one-pass scan of never-repeated keys (report, batch job, crawler) every {@code every} requests. */
    public static int[] withScans(int[] base, int every, int scanLength) {
        int scans = base.length / every;
        int[] out = new int[base.length + scans * scanLength];
        int o = 0, nextScanKey = SCAN_KEYS_FROM;
        for (int i = 0; i < base.length; i++) {
            out[o++] = base[i];
            if ((i + 1) % every == 0) {
                for (int j = 0; j < scanLength; j++) {
                    out[o++] = nextScanKey++;
                }
            }
        }
        return out;
    }

    /** Popularity shifts halfway through: yesterday's hot keys are never read again. */
    public static int[] shifting(int keys, double s, int length, long seed) {
        int[] a = zipf(keys, s, length / 2, seed);
        int[] b = zipf(keys, s, length - length / 2, seed + 1);
        int[] out = Arrays.copyOf(a, length);
        for (int i = 0; i < b.length; i++) {
            out[a.length + i] = b[i] + keys;
        }
        return out;
    }

    public static final int SCAN_KEYS_FROM = 1_000_000;

    /** Hits over requests, leaving out one-time scan keys: they can never hit under any policy. */
    public static double hitRatio(Cache<Integer, Integer> cache, int[] trace) {
        long hits = 0, counted = 0;
        for (int key : trace) {
            boolean hit = cache.get(key) != null;
            if (!hit) {
                cache.put(key, key);
            }
            if (key < SCAN_KEYS_FROM) {
                counted++;
                hits += hit ? 1 : 0;
            }
        }
        return (double) hits / counted;
    }
}
