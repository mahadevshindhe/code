package com.sysdesign.eviction;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class EvictionTest {

    @Test
    void lruEvictsLeastRecentlyUsed() {
        LruCache<String, Integer> c = new LruCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        c.get("a");
        c.put("c", 3);
        assertNull(c.get("b"));
        assertEquals(1, c.get("a"));
        assertEquals(2, c.size());
    }

    @Test
    void fifoIgnoresAccess() {
        FifoCache<String, Integer> c = new FifoCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        c.get("a");
        c.put("c", 3);
        assertNull(c.get("a"));
    }

    @Test
    void lfuEvictsLeastFrequentlyUsedWithLruTieBreak() {
        LfuCache<String, Integer> c = new LfuCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        c.get("a");
        c.get("a");
        c.put("c", 3);           // b (count 1) goes
        assertNull(c.get("b"));
        c.put("d", 4);           // c is the only key with count 1, so c goes
        assertNull(c.get("c"));
        assertEquals(1, c.get("a"));
        assertEquals(4, c.get("d"));
        c.put("a", 10);
        assertEquals(10, c.get("a"));
        LfuCache<String, Integer> zero = new LfuCache<>(0);
        zero.put("x", 1);
        assertNull(zero.get("x"));
    }

    @Test
    void slruProtectsKeysHitTwiceFromScans() {
        SlruCache<Integer, Integer> c = new SlruCache<>(10); // 8 protected, 2 probation
        for (int k = 0; k < 5; k++) {
            c.put(k, k);
            c.get(k);            // second touch -> protected
        }
        for (int scan = 100; scan < 200; scan++) {
            c.put(scan, scan);   // one-off keys only churn probation
        }
        for (int k = 0; k < 5; k++) {
            assertEquals(k, c.get(k));
        }
        assertTrue(c.size() <= 10);
    }

    @Test
    void sampledLruApproachesExactLru() {
        int[] trace = Traces.zipf(2_000, 0.9, 50_000, 5);
        double exact = Traces.hitRatio(new LruCache<>(100), trace);
        double random = Traces.hitRatio(new SampledLruCache<>(100, 1, new Random(1)), trace);
        double sampled10 = Traces.hitRatio(new SampledLruCache<>(100, 10, new Random(1)), trace);
        assertTrue(random < sampled10);
        assertEquals(exact, sampled10, 0.01);
        SampledLruCache<Integer, Integer> small = new SampledLruCache<>(3, 5, new Random(1));
        for (int i = 0; i < 100; i++) {
            small.put(i, i);
        }
        assertEquals(3, small.size());
    }

    @Test
    void beladyIsOptimalOnAKnownTrace() {
        // capacity 2, trace 1 2 3 1 2: on 3, OPT evicts 2 (next used later than 1), so only the second 1 hits
        assertEquals(1.0 / 5, Belady.hitRatio(new int[]{1, 2, 3, 1, 2}, 2), 1e-9);
        assertEquals(3.0 / 5, Belady.hitRatio(new int[]{1, 2, 1, 2, 1}, 2), 1e-9);
    }

    @Test
    void policyRankingOnTheDemoTraces() {
        Map<String, int[]> traces = EvictionDemo.traces();
        int cap = EvictionDemo.CAPACITY;
        for (int[] trace : traces.values()) {
            double opt = Belady.hitRatio(trace, cap);
            for (var policy : EvictionDemo.policies().values()) {
                assertTrue(Traces.hitRatio(policy.apply(cap), trace) <= opt + 1e-9, "nothing beats OPT");
            }
        }
        double lruZipf = Traces.hitRatio(new LruCache<>(cap), traces.get("zipf"));
        double lruScans = Traces.hitRatio(new LruCache<>(cap), traces.get("zipf + scans"));
        double slruZipf = Traces.hitRatio(new SlruCache<>(cap), traces.get("zipf"));
        double slruScans = Traces.hitRatio(new SlruCache<>(cap), traces.get("zipf + scans"));
        assertTrue(lruZipf - lruScans > 0.02, "scans hurt LRU");
        assertTrue(slruZipf - slruScans < 0.005, "SLRU shrugs them off");
        assertTrue(Traces.hitRatio(new LfuCache<>(cap), traces.get("shifting"))
                < Traces.hitRatio(new LruCache<>(cap), traces.get("shifting")), "LFU clings to yesterday's hot keys");
    }

    @Test
    void activeExpiryReclaimsKeysNobodyReads() {
        assertEquals(10_000, EvictionDemo.expiredKeysLeft(false, 60));
        assertTrue(EvictionDemo.expiredKeysLeft(true, 20) < 1_000);
        ManualClock clock = new ManualClock();
        TtlCache c = new TtlCache(clock, new Random(1));
        c.set("k", "v", java.time.Duration.ofSeconds(1));
        assertEquals("v", c.get("k"));
        clock.advance(java.time.Duration.ofSeconds(1));
        assertNull(c.get("k"), "lazy expiry on read");
        assertEquals(0, c.memoryKeys());
    }
}
