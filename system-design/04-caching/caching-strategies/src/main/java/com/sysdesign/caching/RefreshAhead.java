package com.sysdesign.caching;

import java.time.Clock;
import java.time.Duration;

/**
 * Refresh-ahead: when a read finds an entry past a refresh point (say 80% of its TTL), it returns
 * the cached value and reloads in the background, so hot keys never expire in front of a user.
 * Caffeine's refreshAfterWrite does this.
 */
public final class RefreshAhead implements Store {

    private final SimpleCache cache;
    private final Database db;
    private final Clock clock;
    private final Duration ttl;
    private final Duration refreshAfter;
    private int backgroundRefreshes;

    public RefreshAhead(SimpleCache cache, Database db, Clock clock, Duration ttl, double refreshAtShareOfTtl) {
        this.cache = cache;
        this.db = db;
        this.clock = clock;
        this.ttl = ttl;
        this.refreshAfter = Duration.ofMillis((long) (ttl.toMillis() * refreshAtShareOfTtl));
    }

    @Override
    public String read(String key) {
        SimpleCache.Entry e = cache.entry(key);
        String value = cache.get(key);
        if (value == null) {
            value = db.read(key);
            if (value != null) {
                cache.put(key, value, ttl);
            }
            return value;
        }
        if (!clock.instant().isBefore(e.loadedAt().plus(refreshAfter))) {
            // shortcut: refreshes inline after answering; production code reloads on an executor, one load per key.
            backgroundRefreshes++;
            String fresh = db.read(key);
            if (fresh != null) {
                cache.put(key, fresh, ttl);
            }
        }
        return value;
    }

    @Override
    public void write(String key, String value) {
        db.write(key, value);
        cache.delete(key);
    }

    public int backgroundRefreshes() {
        return backgroundRefreshes;
    }
}
