package com.sysdesign.caching;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * An in-process stand-in for Redis or Memcached: values with a TTL, hit and miss counters, and
 * leases (Facebook's memcache paper) so a slow reader cannot put back a value that a writer has
 * already invalidated.
 */
public final class SimpleCache {

    public record Entry(String value, Instant loadedAt, Instant expiresAt) {
    }

    private final Clock clock;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Map<String, Long> leases = new ConcurrentHashMap<>();
    private final AtomicLong leaseSeq = new AtomicLong();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public SimpleCache(Clock clock) {
        this.clock = clock;
    }

    /** Returns null on a miss or an expired entry (expired entries are removed lazily, as in Redis). */
    public String get(String key) {
        Entry e = entry(key);
        (e == null ? misses : hits).incrementAndGet();
        return e == null ? null : e.value();
    }

    /** Like get, without touching the counters. */
    public Entry entry(String key) {
        Entry e = entries.get(key);
        if (e != null && !clock.instant().isBefore(e.expiresAt())) {
            entries.remove(key, e);
            return null;
        }
        return e;
    }

    public void put(String key, String value, Duration ttl) {
        Instant now = clock.instant();
        entries.put(key, new Entry(value, now, now.plus(ttl)));
    }

    /** Removes the value and any outstanding lease, so an in-flight loader can no longer fill it. */
    public void delete(String key) {
        entries.remove(key);
        leases.remove(key);
    }

    /** Taken on a miss, before reading the database. */
    public long lease(String key) {
        long token = leaseSeq.incrementAndGet();
        leases.put(key, token);
        return token;
    }

    /** Fills the cache only if no delete happened since the lease was taken. */
    public boolean putWithLease(String key, String value, Duration ttl, long token) {
        if (!leases.remove(key, token)) {
            return false;
        }
        put(key, value, ttl);
        return true;
    }

    public long hits() {
        return hits.get();
    }

    public long misses() {
        return misses.get();
    }

    public double hitRatio() {
        long total = hits.get() + misses.get();
        return total == 0 ? 0 : (double) hits.get() / total;
    }

    public int size() {
        return entries.size();
    }
}
