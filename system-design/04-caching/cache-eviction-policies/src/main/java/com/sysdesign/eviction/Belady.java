package com.sysdesign.eviction;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Belady's optimal policy (MIN, 1966): evict the key whose next use is furthest in the future.
 * Needs the whole future trace, so it only exists offline, as the upper bound for every real policy.
 */
public final class Belady {

    private Belady() {
    }

    public static double hitRatio(int[] trace, int capacity) {
        int n = trace.length;
        int[] nextUse = new int[n];
        Map<Integer, Integer> seen = new HashMap<>();
        for (int i = n - 1; i >= 0; i--) {
            nextUse[i] = seen.getOrDefault(trace[i], Integer.MAX_VALUE - (n - i)); // distinct "never" per key
            seen.put(trace[i], i);
        }
        Set<Integer> cached = new HashSet<>();
        Map<Integer, Integer> keyNext = new HashMap<>();
        TreeSet<long[]> byNext = new TreeSet<>((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
        long hits = 0, counted = 0;
        for (int i = 0; i < n; i++) {
            int key = trace[i];
            if (key < Traces.SCAN_KEYS_FROM) {
                counted++;
            }
            if (cached.contains(key)) {
                hits += key < Traces.SCAN_KEYS_FROM ? 1 : 0;
                byNext.remove(new long[]{keyNext.get(key), key});
            } else {
                if (cached.size() == capacity) {
                    long[] victim = byNext.pollLast();
                    cached.remove((int) victim[1]);
                }
                cached.add(key);
            }
            keyNext.put(key, nextUse[i]);
            byNext.add(new long[]{nextUse[i], key});
        }
        return (double) hits / counted;
    }
}
