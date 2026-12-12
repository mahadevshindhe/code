package com.sysdesign.scalability.caching;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * Cache-aside: check the cache, and on a miss load from the database and fill the cache.
 * Every hit is a read the database never sees, which is how caches scale read-heavy systems.
 * <p>
 * Spring equivalent: {@code @Cacheable("products")}. Eviction and TTLs are covered in Module 04.
 */
public class CacheAsideRepository<K, V> {

    private final Function<K, V> database;
    private final Map<K, V> cache = new ConcurrentHashMap<>();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong dbCalls = new AtomicLong();

    public CacheAsideRepository(Function<K, V> database) {
        this.database = database;
    }

    public V get(K key) {
        V cached = cache.get(key);
        if (cached != null) {
            hits.incrementAndGet();
            return cached;
        }
        dbCalls.incrementAndGet();
        V value = database.apply(key);
        if (value != null) cache.put(key, value);
        return value;
    }

    /** Writes go to the database, then the cached copy is dropped so the next read reloads it. */
    public void update(K key, V value, java.util.function.BiConsumer<K, V> dbWrite) {
        dbWrite.accept(key, value);
        cache.remove(key);
    }

    public long hits() { return hits.get(); }
    public long dbCalls() { return dbCalls.get(); }

    public double hitRatio() {
        long total = hits.get() + dbCalls.get();
        return total == 0 ? 0 : (double) hits.get() / total;
    }
}
