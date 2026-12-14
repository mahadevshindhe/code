package com.sysdesign.caching;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.sysdesign.caching.StrategiesDemo.*;
import static org.junit.jupiter.api.Assertions.*;

class StrategiesTest {

    @Test
    void cacheAsideLoadsOnMissAndDeletesOnWrite() {
        Ctx c = new Ctx();
        c.db.seed("k", "1");
        CacheAside store = new CacheAside(c.cache, c.db, Duration.ofSeconds(10));
        assertEquals("1", store.read("k"));
        assertEquals("1", store.read("k"));
        assertEquals(1, c.db.reads());
        store.write("k", "2");
        assertEquals("2", store.read("k"));
        assertEquals(2, c.db.reads());
        c.clock.advance(Duration.ofSeconds(10));
        store.read("k");
        assertEquals(3, c.db.reads(), "expired after the TTL");
        assertNull(store.read("missing"));
    }

    @Test
    void writeThroughKeepsTheCacheWarm() {
        Ctx c = new Ctx();
        ReadWriteThrough store = new ReadWriteThrough(c.cache, c.db, Duration.ofSeconds(10));
        store.write("k", "1");
        assertEquals("1", store.read("k"));
        assertEquals(0, c.db.reads());
        assertEquals("1", c.db.peek("k"));
    }

    @Test
    void writeBehindCoalescesAndLosesUnflushedWrites() {
        Ctx c = new Ctx();
        WriteBehind store = new WriteBehind(c.cache, c.db, Duration.ofSeconds(10));
        for (int i = 0; i < 100; i++) {
            store.write("k" + (i % 3), "" + i);
        }
        assertNull(c.db.peek("k0"), "nothing reaches the database before a flush");
        assertEquals(3, store.flush());
        assertEquals(1, c.db.writeRoundTrips());
        assertEquals("99", c.db.peek("k0"));
        store.write("k0", "new");
        c.cache.delete("k0");
        assertEquals("new", store.read("k0"), "reads see queued writes even after cache eviction");
        assertEquals(1, store.crash());
        assertEquals("99", c.db.peek("k0"));
    }

    @Test
    void workloadOrdering() {
        WorkloadResult aside = runWorkload("cache-aside", c -> new CacheAside(c.cache, c.db, TTL));
        WorkloadResult through = runWorkload("through", c -> new ReadWriteThrough(c.cache, c.db, TTL));
        WorkloadResult behind = runWorkload("behind", c -> new WriteBehind(c.cache, c.db, TTL));
        assertTrue(aside.hitRatio() > 0.7);
        assertTrue(through.hitRatio() > aside.hitRatio(), "write-through doesn't throw away fresh values");
        assertTrue(behind.dbWriteRoundTrips() * 5 < through.dbWriteRoundTrips());
        assertTrue(behind.rowsWritten() < through.rowsWritten(), "repeated writes to a key collapse");
    }

    @Test
    void leasesPreventTheStaleSetRace() {
        assertEquals("100", staleSetScenario(false));
        assertEquals("80 (miss, reloaded)", staleSetScenario(true));
    }

    @Test
    void jitterSpreadsExpiries() {
        assertEquals(10_000, peakExpiriesPerSecond(0));
        assertTrue(peakExpiriesPerSecond(0.10) < 300);
    }

    @Test
    void refreshAheadHidesExpiryFromReaders() {
        assertEquals(20, hotKeyMisses(false)[0]);
        int[] ahead = hotKeyMisses(true);
        assertEquals(1, ahead[0]);
        assertTrue(ahead[1] >= 20);
    }
}
