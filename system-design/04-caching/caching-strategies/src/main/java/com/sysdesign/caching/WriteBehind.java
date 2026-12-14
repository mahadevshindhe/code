package com.sysdesign.caching;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Write-behind (write-back): writes go to the cache and are acknowledged at once; dirty keys are
 * flushed to the database later in batches, and repeated writes to one key collapse into one row.
 * Fast writes and far fewer database round trips, but acknowledged writes are lost if the cache dies
 * before a flush.
 */
public final class WriteBehind implements Store {

    private final SimpleCache cache;
    private final Database db;
    private final Duration ttl;
    private final Map<String, String> dirty = new LinkedHashMap<>();

    public WriteBehind(SimpleCache cache, Database db, Duration ttl) {
        this.cache = cache;
        this.db = db;
        this.ttl = ttl;
    }

    @Override
    public String read(String key) {
        String cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            String pending = dirty.get(key); // never read the database while a newer write is queued
            if (pending != null) {
                return pending;
            }
        }
        String value = db.read(key);
        if (value != null) {
            cache.put(key, value, ttl);
        }
        return value;
    }

    @Override
    public synchronized void write(String key, String value) {
        cache.put(key, value, ttl);
        dirty.put(key, value);
    }

    /** Called on a timer or when the queue is large. Returns the rows written. */
    public synchronized int flush() {
        int n = dirty.size();
        db.writeAll(new LinkedHashMap<>(dirty));
        dirty.clear();
        return n;
    }

    /** The cache node dies: unflushed writes are gone. Returns how many keys were lost. */
    public synchronized int crash() {
        int lost = dirty.size();
        dirty.clear();
        return lost;
    }

    public synchronized int pending() {
        return dirty.size();
    }
}
