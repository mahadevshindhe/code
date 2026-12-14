package com.sysdesign.caching;

import java.time.Duration;

/**
 * Read-through + write-through: the application talks only to the cache; the cache loads misses
 * itself and writes every update to the database synchronously before acknowledging. Examples:
 * Caffeine LoadingCache, Hazelcast/Ehcache MapLoader and MapStore, DynamoDB DAX.
 */
public final class ReadWriteThrough implements Store {

    private final SimpleCache cache;
    private final Database db;
    private final Duration ttl;

    public ReadWriteThrough(SimpleCache cache, Database db, Duration ttl) {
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
        String value = db.read(key);
        if (value != null) {
            cache.put(key, value, ttl);
        }
        return value;
    }

    @Override
    public void write(String key, String value) {
        db.write(key, value);
        cache.put(key, value, ttl); // the fresh value is cached, so the next read is a hit
    }
}
