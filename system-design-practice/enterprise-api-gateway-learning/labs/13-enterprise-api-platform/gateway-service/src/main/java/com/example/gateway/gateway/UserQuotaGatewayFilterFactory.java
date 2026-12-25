package com.example.gateway.gateway;

import java.util.List;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Limits each authenticated user per policy. Based on Lab 03, but the key comes from the validated token. */
@Component
public class UserQuotaGatewayFilterFactory extends AbstractGatewayFilterFactory<UserQuotaGatewayFilterFactory.Config> {

    public static class Config {

        private String policy;

        public void setPolicy(String policy) {
            this.policy = policy;
        }
    }

    private final RedisRateLimiter limiter;
    private final QuotaProperties properties;
    private final ProblemWriter problems;
    private final MeterRegistry meters;

    public UserQuotaGatewayFilterFactory(RedisRateLimiter limiter, QuotaProperties properties, ProblemWriter problems,
            MeterRegistry meters) {
        super(Config.class);
        this.limiter = limiter;
        this.properties = properties;
        this.problems = problems;
        this.meters = meters;
        properties.quotas().forEach((name, quota) -> limiter.getConfig().put(name, new RedisRateLimiter.Config()
                .setReplenishRate(quota.rate()).setBurstCapacity(quota.burst())));
    }

    @Override
    public List<String> shortcutFieldOrder() {
        return List.of("policy");
    }

    @Override
    public GatewayFilter apply(Config config) {
        if (!properties.quotas().containsKey(config.policy)) {
            throw new IllegalArgumentException("Unknown quota: " + config.policy);
        }
        return (exchange, chain) -> exchange.getPrincipal()
                .switchIfEmpty(Mono.error(() -> new IllegalStateException("UserQuota needs an authenticated route.")))
                .flatMap(user -> limiter.isAllowed(config.policy, user.getName()))
                .flatMap(result -> {
                    String remaining = result.getHeaders().get(RedisRateLimiter.REMAINING_HEADER);
                    if (remaining.equals("-1")) { // Redis failed: stay available, but make it visible
                        meters.counter("quota.store.errors", "policy", config.policy).increment();
                        return chain.filter(exchange);
                    }
                    HttpHeaders headers = exchange.getResponse().getHeaders();
                    headers.set(RedisRateLimiter.REMAINING_HEADER, remaining);
                    if (result.isAllowed()) {
                        return chain.filter(exchange);
                    }
                    meters.counter("quota.rejected", "policy", config.policy).increment();
                    headers.set(HttpHeaders.RETRY_AFTER, "1");
                    return problems.write(exchange, HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Slow down.");
                });
    }
}
