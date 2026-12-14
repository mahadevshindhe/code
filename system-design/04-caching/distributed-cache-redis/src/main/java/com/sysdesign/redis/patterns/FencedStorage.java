package com.sysdesign.redis.patterns;

import java.util.ArrayList;
import java.util.List;

/**
 * The resource the lock protects (a file, a row, an external API). It remembers the highest fencing
 * token it has seen and rejects writes carrying an older one (Kleppmann, "How to do distributed locking").
 */
public final class FencedStorage {

    private long highestToken;
    private final List<String> log = new ArrayList<>();

    public synchronized boolean write(long fencingToken, String value) {
        if (fencingToken < highestToken) {
            return false;
        }
        highestToken = fencingToken;
        log.add(value);
        return true;
    }

    public synchronized List<String> log() {
        return List.copyOf(log);
    }
}
