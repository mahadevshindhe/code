package com.sysdesign.redis.patterns;

import com.sysdesign.redis.server.RedisConnection;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * A single-instance Redis lock: SET key token NX PX ttl to acquire; delete only if the value is still
 * our token to release (Redis docs use a Lua script; this uses WATCH/MULTI/EXEC, same effect).
 * The TTL means a crashed holder can't block everyone forever, and also that a paused holder can
 * lose the lock without knowing it, hence fencing tokens.
 */
public final class RedisLock {

    private final RedisConnection redis;

    public RedisLock(RedisConnection redis) {
        this.redis = redis;
    }

    /** Returns the owner token, or null if someone else holds the lock. */
    public String tryAcquire(String name, Duration ttl) {
        String token = UUID.randomUUID().toString();
        Object reply = redis.call("SET", "lock:" + name, token, "NX", "PX", Long.toString(ttl.toMillis()));
        return reply == null ? null : token;
    }

    /** Monotonic number handed out with each acquisition; storage rejects writes with an older one. */
    public long fencingToken(String name) {
        return (Long) redis.call("INCR", "fence:" + name);
    }

    /** Deletes the lock only if we still own it. */
    public boolean release(String name, String token) {
        String key = "lock:" + name;
        while (true) {
            redis.call("WATCH", key);
            if (!token.equals(redis.call("GET", key))) {
                redis.call("UNWATCH");
                return false; // expired, and maybe someone else holds it now
            }
            redis.call("MULTI");
            redis.call("DEL", key);
            if (redis.call("EXEC") instanceof List<?>) {
                return true;
            }
            // the key changed between GET and EXEC: look again
        }
    }

    /** What not to do: deletes whoever's lock is there. */
    public void unsafeRelease(String name) {
        redis.call("DEL", "lock:" + name);
    }
}
