package com.sysdesign.eviction;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Expiry the way Redis does it. Lazy: an expired key is deleted when someone reads it. Active: a
 * background cycle (10 times a second by default) samples 20 keys that have a TTL, deletes the
 * expired ones, and repeats while more than 25% of the sample was expired. Lazy alone leaks memory
 * for keys nobody reads again.
 */
public final class TtlCache {

    private final Clock clock;
    private final Random random;
    private final Map<String, Instant> expiresAt = new HashMap<>();
    private final Map<String, String> values = new HashMap<>();
    private final List<String> keys = new ArrayList<>();
    private final Map<String, Integer> positions = new HashMap<>();

    public TtlCache(Clock clock, Random random) {
        this.clock = clock;
        this.random = random;
    }

    public void set(String key, String value, Duration ttl) {
        if (!values.containsKey(key)) {
            positions.put(key, keys.size());
            keys.add(key);
        }
        values.put(key, value);
        expiresAt.put(key, clock.instant().plus(ttl));
    }

    public String get(String key) {
        if (isExpired(key)) {
            delete(key);
            return null;
        }
        return values.get(key);
    }

    /** One active expiry cycle. Returns the keys deleted. */
    public int activeExpireCycle() {
        int deleted = 0;
        for (int round = 0; round < 16 && !keys.isEmpty(); round++) { // bounded so one cycle can't block the server
            int expired = 0;
            int sample = Math.min(20, keys.size());
            for (int i = 0; i < sample && !keys.isEmpty(); i++) {
                String key = keys.get(random.nextInt(keys.size()));
                if (isExpired(key)) {
                    delete(key);
                    expired++;
                }
            }
            deleted += expired;
            if (expired <= sample / 4) {
                break;
            }
        }
        return deleted;
    }

    private boolean isExpired(String key) {
        Instant t = expiresAt.get(key);
        return t != null && !clock.instant().isBefore(t);
    }

    private void delete(String key) {
        values.remove(key);
        expiresAt.remove(key);
        int pos = positions.remove(key);
        String last = keys.removeLast();
        if (pos < keys.size()) {
            keys.set(pos, last);
            positions.put(last, pos);
        }
    }

    /** Keys held in memory, expired or not. */
    public int memoryKeys() {
        return values.size();
    }
}
