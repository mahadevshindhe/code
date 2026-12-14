package com.sysdesign.eviction;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.IntFunction;

/** Runs every eviction scenario in order. */
public class EvictionDemo {

    public static final int CAPACITY = 500;

    public static void main(String[] args) {
        workloads();
        capacityCurve();
        sampledLru();
        ttlExpiry();
    }

    /** The policies compared, built fresh for each trace. */
    public static Map<String, IntFunction<Cache<Integer, Integer>>> policies() {
        Map<String, IntFunction<Cache<Integer, Integer>>> p = new LinkedHashMap<>();
        p.put("FIFO", FifoCache::new);
        p.put("LRU", LruCache::new);
        p.put("LFU", LfuCache::new);
        p.put("SLRU", SlruCache::new);
        return p;
    }

    public static Map<String, int[]> traces() {
        Map<String, int[]> t = new LinkedHashMap<>();
        int[] zipf = Traces.zipf(10_000, 0.9, 200_000, 42);
        t.put("zipf", zipf);
        t.put("zipf + scans", Traces.withScans(zipf, 2_000, 1_000));
        t.put("shifting", Traces.shifting(10_000, 0.9, 200_000, 42));
        return t;
    }

    static void workloads() {
        header("1. Hit ratio by policy: 10,000 keys, cache holds 500 (5%); scan requests not counted, they can never hit");
        System.out.printf("%-14s", "trace");
        policies().keySet().forEach(name -> System.out.printf("%8s", name));
        System.out.printf("%14s%n", "OPT (Belady)");
        traces().forEach((name, trace) -> {
            System.out.printf("%-14s", name);
            policies().values().forEach(f -> System.out.printf("%7.1f%%", 100 * Traces.hitRatio(f.apply(CAPACITY), trace)));
            System.out.printf("%13.1f%%%n", 100 * Belady.hitRatio(trace, CAPACITY));
        });
    }

    static void capacityCurve() {
        header("2. Hit ratio vs cache size (LRU, zipf): diminishing returns");
        int[] trace = Traces.zipf(10_000, 0.9, 200_000, 42);
        for (int size : new int[]{100, 500, 1000, 2000, 5000}) {
            System.out.printf("%5d entries (%2d%% of keys) -> %5.1f%%%n", size, size / 100, 100 * Traces.hitRatio(new LruCache<>(size), trace));
        }
    }

    static void sampledLru() {
        header("3. Redis approximated LRU: evict the oldest of N random samples (zipf, 500 entries)");
        int[] trace = Traces.zipf(10_000, 0.9, 200_000, 42);
        for (int samples : new int[]{1, 3, 5, 10}) {
            System.out.printf("samples=%-2d %s -> %5.1f%%%n", samples, samples == 1 ? "(random)" : "        ",
                    100 * Traces.hitRatio(new SampledLruCache<>(CAPACITY, samples, new Random(1)), trace));
        }
        System.out.printf("exact LRU            -> %5.1f%%%n", 100 * Traces.hitRatio(new LruCache<>(CAPACITY), trace));
    }

    /** Keys still in memory after writing 10,000 never-read keys with a 10 s TTL and waiting {@code seconds}. */
    public static int expiredKeysLeft(boolean activeExpiry, int seconds) {
        ManualClock clock = new ManualClock();
        TtlCache cache = new TtlCache(clock, new Random(3));
        for (int i = 0; i < 10_000; i++) {
            cache.set("session:" + i, "x", Duration.ofSeconds(10));
        }
        for (int i = 0; i < 1_000; i++) {
            cache.set("user:" + i, "x", Duration.ofHours(1)); // long-lived keys share the keyspace
        }
        for (int tick = 0; tick < seconds * 10; tick++) {
            clock.advance(Duration.ofMillis(100));
            if (activeExpiry) {
                cache.activeExpireCycle();
            }
        }
        return cache.memoryKeys() - 1_000;
    }

    static void ttlExpiry() {
        header("4. TTL expiry: 10,000 session keys (10 s TTL, never read again) + 1,000 long-lived keys");
        System.out.printf("lazy only               -> after 60 s, %,d expired keys still use memory%n", expiredKeysLeft(false, 60));
        System.out.printf("lazy + active (10 Hz)   -> after 11 s: %,d   after 12 s: %,d   after 20 s: %,d%n",
                expiredKeysLeft(true, 11), expiredKeysLeft(true, 12), expiredKeysLeft(true, 20));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
