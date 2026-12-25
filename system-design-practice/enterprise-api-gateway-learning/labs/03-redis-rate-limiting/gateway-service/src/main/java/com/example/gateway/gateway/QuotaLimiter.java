package com.example.gateway.gateway;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Takes tokens from a bucket that is stored in Redis, or in memory for the comparison in exercise 5. */
@Component
public class QuotaLimiter {

    /** @param remaining tokens left, or -1 if the store failed and nothing was counted */
    public record Decision(boolean allowed, long remaining) {

        boolean storeFailed() {
            return remaining < 0;
        }
    }

    private record Bucket(double tokens, long nanos, boolean allowed) {
    }

    private final RedisRateLimiter redis;
    private final QuotaProperties properties;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public QuotaLimiter(RedisRateLimiter redis, QuotaProperties properties) {
        this.redis = redis;
        this.properties = properties;
        // RedisRateLimiter looks its settings up by "route ID"; policy names are used instead,
        // so that several routes and plans can share one filter.
        properties.policies().forEach((name, policy) -> redis.getConfig().put(name, new RedisRateLimiter.Config()
                .setReplenishRate(policy.replenishRate())
                .setBurstCapacity(policy.burstCapacity())
                .setRequestedTokens(policy.requestedTokens())));
    }

    public Mono<Decision> take(String policy, String key) {
        if (properties.store() == QuotaProperties.Store.MEMORY) {
            return Mono.fromSupplier(() -> takeInMemory(properties.policies().get(policy), policy + ":" + key));
        }
        // On a Redis error the limiter answers "allowed" with -1 remaining tokens.
        return redis.isAllowed(policy, key).map(response -> new Decision(response.isAllowed(),
                Long.parseLong(response.getHeaders().get(RedisRateLimiter.REMAINING_HEADER))));
    }

    // shortcut: buckets are never evicted, use a cache with expiry if this is ever more than a demonstration
    private Decision takeInMemory(QuotaProperties.Policy policy, String key) {
        long now = System.nanoTime();
        Bucket bucket = buckets.compute(key, (ignored, old) -> {
            double tokens = old == null ? policy.burstCapacity()
                    : Math.min(policy.burstCapacity(), old.tokens() + (now - old.nanos()) / 1e9 * policy.replenishRate());
            boolean allowed = tokens >= policy.requestedTokens();
            return new Bucket(allowed ? tokens - policy.requestedTokens() : tokens, now, allowed);
        });
        return new Decision(bucket.allowed(), (long) bucket.tokens());
    }
}
