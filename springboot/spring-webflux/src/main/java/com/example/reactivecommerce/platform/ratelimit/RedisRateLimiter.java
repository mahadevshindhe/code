package com.example.reactivecommerce.platform.ratelimit;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Distributed fixed-window rate limiter on Redis. Every instance shares the counters, so an
 * attacker gains nothing by spreading attempts across instances. An in-process limiter (such as
 * Resilience4j's RateLimiter) cannot give that, and it would need one instance per key, an
 * unbounded number when the keys are usernames.
 *
 * <p>The Lua script runs atomically in Redis. With separate INCR and EXPIRE calls, a crash
 * between the two would leave a counter with no TTL: a permanent lockout.
 */
@Component
public class RedisRateLimiter {

    public record Decision(boolean allowed, long count, Duration retryAfter) {
    }

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);
    private static final Duration REDIS_TIMEOUT = Duration.ofMillis(200);

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final RedisScript<List<Long>> FIXED_WINDOW = (RedisScript) RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return {count, redis.call('PTTL', KEYS[1])}""", List.class);

    private final ReactiveStringRedisTemplate redis;

    public RedisRateLimiter(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Counts one attempt for {@code key} and decides whether it is within {@code limit} per
     * {@code window}. <b>Fails open</b>: if Redis is unreachable the attempt is allowed and logged.
     * Locking every user out because the limiter's store is down would turn a Redis outage into a
     * login outage. Use fail-closed instead for limits that protect money or a fragile partner.
     */
    public Mono<Decision> acquire(String key, int limit, Duration window) {
        return redis.execute(FIXED_WINDOW, List.of("ratelimit:" + key), List.of(Long.toString(window.toMillis())))
                .next()
                .publishOn(Schedulers.parallel()) // leave Lettuce's single I/O thread (see RedisProductCache)
                .map(result -> {
                    long count = result.get(0);
                    Duration retryAfter = Duration.ofMillis(Math.max(result.get(1), 0));
                    return new Decision(count <= limit, count, retryAfter);
                })
                .timeout(REDIS_TIMEOUT)
                .onErrorResume(e -> {
                    log.warn("Rate limiter unavailable, allowing request for {}: {}", key, e.toString());
                    return Mono.just(new Decision(true, 0, Duration.ZERO));
                });
    }
}
