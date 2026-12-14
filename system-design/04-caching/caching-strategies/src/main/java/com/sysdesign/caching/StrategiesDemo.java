package com.sysdesign.caching;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

/** Runs every caching strategy scenario in order. */
public class StrategiesDemo {

    static final Duration TTL = Duration.ofSeconds(60);
    static final int KEYS = 1000;

    public static void main(String[] args) {
        compareStrategies();
        writeBehindDurability();
        staleSetRace();
        updateInsteadOfDeleteRace();
        ttlJitter();
        refreshAhead();
    }

    public record WorkloadResult(String strategy, double hitRatio, long dbReads, long dbWriteRoundTrips, long rowsWritten, double meanReadMs) {
    }

    /** 20,000 operations, 90% reads, Zipf-distributed keys, 10 ms apart; write-behind flushes every second. */
    public static WorkloadResult runWorkload(String name, Function<Ctx, Store> factory) {
        Ctx ctx = new Ctx();
        for (int i = 0; i < KEYS; i++) {
            ctx.db.seed("product:" + i, "v0");
        }
        Store store = factory.apply(ctx);
        Zipf zipf = new Zipf(KEYS, 1.0, new Random(42));
        Random rnd = new Random(7);
        long reads = 0;
        for (int op = 1; op <= 20_000; op++) {
            ctx.clock.advance(Duration.ofMillis(10));
            String key = "product:" + zipf.next();
            if (rnd.nextInt(10) == 0) {
                store.write(key, "v" + op);
            } else {
                store.read(key);
                reads++;
            }
            if (store instanceof WriteBehind wb && op % 100 == 0) {
                wb.flush();
            }
        }
        double hit = ctx.cache.hitRatio();
        long misses = name.equals("no cache") ? reads : ctx.cache.misses();
        double meanMs = name.equals("no cache") ? 10 : (ctx.cache.hits() * 1.0 + misses * 11.0) / reads;
        return new WorkloadResult(name, hit, ctx.db.reads(), ctx.db.writeRoundTrips(), ctx.db.rowsWritten(), meanMs);
    }

    public static final class Ctx {
        public final ManualClock clock = new ManualClock();
        public final SimpleCache cache = new SimpleCache(clock);
        public final Database db = new Database();
    }

    static void compareStrategies() {
        header("1. 20,000 ops (90% reads, Zipf keys over 1,000 products), cache hit 1 ms, database 10 ms");
        System.out.printf("%-20s %8s %9s %12s %12s %10s%n", "strategy", "hit %", "db reads", "db write RTs", "rows written", "mean read");
        for (WorkloadResult r : new WorkloadResult[]{
                runWorkload("no cache", c -> new Store() {
                    public String read(String k) { return c.db.read(k); }
                    public void write(String k, String v) { c.db.write(k, v); }
                }),
                runWorkload("cache-aside", c -> new CacheAside(c.cache, c.db, TTL)),
                runWorkload("read/write-through", c -> new ReadWriteThrough(c.cache, c.db, TTL)),
                runWorkload("write-behind (1 s)", c -> new WriteBehind(c.cache, c.db, TTL))}) {
            System.out.printf("%-20s %7.1f%% %9d %12d %12d %8.2f ms%n", r.strategy(), 100 * r.hitRatio(), r.dbReads(),
                    r.dbWriteRoundTrips(), r.rowsWritten(), r.meanReadMs());
        }
    }

    static void writeBehindDurability() {
        header("2. Write-behind: batching and what a crash costs");
        Ctx c = new Ctx();
        WriteBehind wb = new WriteBehind(c.cache, c.db, TTL);
        for (int i = 0; i < 1000; i++) {
            wb.write("counter:" + (i % 10), "" + i);
        }
        int rows = wb.flush();
        System.out.printf("1,000 writes to 10 keys -> flush wrote %d rows in %d round trip(s)%n", rows, c.db.writeRoundTrips());
        for (int i = 0; i < 500; i++) {
            wb.write("counter:" + (i % 10), "late-" + i);
        }
        System.out.printf("500 more acknowledged writes, then the cache node dies before the next flush -> all 500 lost (%d keys), database still has %s%n",
                wb.crash(), c.db.peek("counter:9"));
    }

    /** Returns the value cached after a slow reader races a writer. */
    public static String staleSetScenario(boolean useLease) {
        Ctx c = new Ctx();
        c.db.seed("price:42", "100");
        // T1 (reader) misses, takes a lease, reads the old row ... and then stalls (GC pause, slow network)
        c.cache.get("price:42");
        long lease = c.cache.lease("price:42");
        String t1Value = c.db.read("price:42");
        // T2 (writer) updates the row and deletes the cache entry
        c.db.write("price:42", "80");
        c.cache.delete("price:42");
        // T1 resumes and fills the cache with what it read
        if (useLease) {
            c.cache.putWithLease("price:42", t1Value, TTL, lease);
        } else {
            c.cache.put("price:42", t1Value, TTL);
        }
        String cached = c.cache.get("price:42");
        return cached == null ? c.db.read("price:42") + " (miss, reloaded)" : cached;
    }

    static void staleSetRace() {
        header("3. Cache-aside race: slow reader puts back a value the writer just invalidated (db now has 80)");
        System.out.println("plain set   -> cache serves " + staleSetScenario(false) + " until the TTL expires (60 s)");
        System.out.println("with lease  -> cache serves " + staleSetScenario(true) + "  (the stale fill was rejected)");
    }

    static void updateInsteadOfDeleteRace() {
        header("4. Why writers delete instead of set: two writers, database and cache updated in different orders");
        Ctx c = new Ctx();
        c.db.write("stock:7", "5");       // writer A
        c.db.write("stock:7", "4");       // writer B
        c.cache.put("stock:7", "4", Duration.ofDays(1)); // B sets the cache first ...
        c.cache.put("stock:7", "5", Duration.ofDays(1)); // ... A, delayed, overwrites it with its older value
        System.out.printf("set-on-write: database=%s cache=%s (wrong until expiry)%n", c.db.peek("stock:7"), c.cache.get("stock:7"));
        c.cache.delete("stock:7");
        c.cache.delete("stock:7");
        System.out.printf("delete-on-write: both writers delete -> next read loads %s%n", new CacheAside(c.cache, c.db, TTL).read("stock:7"));
    }

    /** Max keys expiring in any one second when 10,000 keys are loaded in the same second. */
    public static int peakExpiriesPerSecond(double jitter) {
        Random rnd = new Random(1);
        Map<Long, Integer> perSecond = new TreeMap<>();
        Instant loadedAt = Instant.parse("2026-01-01T00:00:00Z");
        for (int i = 0; i < 10_000; i++) {
            long ttlSeconds = Math.round(300 * (1 + jitter * (2 * rnd.nextDouble() - 1)));
            perSecond.merge(loadedAt.plusSeconds(ttlSeconds).getEpochSecond(), 1, Integer::sum);
        }
        return perSecond.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    static void ttlJitter() {
        header("5. TTL jitter: 10,000 keys warmed at deploy time with a 300 s TTL");
        System.out.printf("fixed TTL     -> %,5d keys expire in the same second (synchronized miss storm on the database)%n", peakExpiriesPerSecond(0));
        System.out.printf("TTL +/- 10%%   -> %,5d keys in the busiest second%n", peakExpiriesPerSecond(0.10));
    }

    /** Reads one hot key every 100 ms for 10 minutes; returns the reads that waited for the database. */
    public static int[] hotKeyMisses(boolean refreshAhead) {
        Ctx c = new Ctx();
        c.db.seed("home:feed", "v");
        Duration ttl = Duration.ofSeconds(30);
        Store store = refreshAhead ? new RefreshAhead(c.cache, c.db, c.clock, ttl, 0.8) : new CacheAside(c.cache, c.db, ttl);
        for (int i = 0; i < 6000; i++) {
            store.read("home:feed");
            c.clock.advance(Duration.ofMillis(100));
        }
        return new int[]{(int) c.cache.misses(), refreshAhead ? ((RefreshAhead) store).backgroundRefreshes() : 0};
    }

    static void refreshAhead() {
        header("6. Refresh-ahead: a hot key read 10x per second for 10 minutes, TTL 30 s");
        int[] aside = hotKeyMisses(false);
        int[] ahead = hotKeyMisses(true);
        System.out.printf("cache-aside    -> %d user-facing misses (every expiry, someone waits for the database)%n", aside[0]);
        System.out.printf("refresh-ahead  -> %d user-facing miss (cold start), %d background refreshes at 80%% of TTL%n", ahead[0], ahead[1]);
    }

    /** Zipf(s) sampler over ranks 0..n-1: rank 0 is the most popular. */
    public static final class Zipf {
        private final double[] cdf;
        private final Random rnd;

        public Zipf(int n, double s, Random rnd) {
            this.rnd = rnd;
            cdf = new double[n];
            double sum = 0;
            for (int i = 0; i < n; i++) {
                sum += 1 / Math.pow(i + 1, s);
                cdf[i] = sum;
            }
            for (int i = 0; i < n; i++) {
                cdf[i] /= sum;
            }
        }

        public int next() {
            int i = java.util.Arrays.binarySearch(cdf, rnd.nextDouble());
            return i >= 0 ? i : Math.min(-i - 1, cdf.length - 1);
        }
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
