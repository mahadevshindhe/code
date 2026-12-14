package com.sysdesign.caching;

import java.time.Duration;

/**
 * Cache-aside (lazy loading): the application checks the cache, loads from the database on a miss and
 * fills the cache; on writes it updates the database and deletes the cached value. The most common
 * pattern with Redis and Memcached.
 */
public final class CacheAside implements Store {

    private final SimpleCache cache;
    private final Database db;
    private final Duration ttl;

    public CacheAside(SimpleCache cache, Database db, Duration ttl) {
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
        long lease = cache.lease(key);
        String value = db.read(key);
        if (value != null) {
            cache.putWithLease(key, value, ttl, lease);
        }
        return value;
    }

    @Override
    public void write(String key, String value) {
        db.write(key, value);   // database first: it is the source of truth
        cache.delete(key);      // delete, don't set: see the race scenarios
    }
}
