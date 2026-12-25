package com.example.gateway.gateway;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

/**
 * Replaces the built-in RequestRateLimiter, which returns an empty 429 without Retry-After,
 * answers 403 for a missing key and always fails open.
 */
@Component
public class QuotaGatewayFilterFactory extends AbstractGatewayFilterFactory<QuotaGatewayFilterFactory.Config> {

    public enum KeySource { CLIENT, USER, IP }

    public static class Config {

        private KeySource key;
        private String policy;
        private boolean failClosed;

        public void setKey(KeySource key) {
            this.key = key;
        }

        /** Fixed policy; if absent, the plan of the client applies. */
        public void setPolicy(String policy) {
            this.policy = policy;
        }

        public void setFailClosed(boolean failClosed) {
            this.failClosed = failClosed;
        }
    }

    private final QuotaLimiter limiter;
    private final QuotaProperties properties;
    private final ProblemWriter problems;
    private final MeterRegistry meters;

    public QuotaGatewayFilterFactory(QuotaLimiter limiter, QuotaProperties properties, ProblemWriter problems,
            MeterRegistry meters) {
        super(Config.class);
        this.limiter = limiter;
        this.properties = properties;
        this.problems = problems;
        this.meters = meters;
    }

    @Override
    public GatewayFilter apply(Config config) {
        if (config.policy != null && !properties.policies().containsKey(config.policy)) {
            throw new IllegalArgumentException("Unknown quota policy: " + config.policy);
        }
        return (exchange, chain) -> {
            String identity = identity(exchange, config.key);
            if (identity == null) {
                return problems.write(exchange, HttpStatus.UNAUTHORIZED, "A known client or user identity is required.");
            }
            String policyName = config.policy != null ? config.policy : properties.clients().get(identity);
            QuotaProperties.Policy policy = properties.policies().get(policyName);

            return limiter.take(policyName, hash(identity)).flatMap(decision -> {
                if (decision.storeFailed()) {
                    meters.counter("quota.store.errors", "policy", policyName).increment();
                    return config.failClosed
                            ? problems.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, "Quotas cannot be checked at the moment.")
                            : chain.filter(exchange);
                }
                HttpHeaders headers = exchange.getResponse().getHeaders();
                headers.set(RedisRateLimiter.REMAINING_HEADER, String.valueOf(decision.remaining()));
                headers.set(RedisRateLimiter.BURST_CAPACITY_HEADER, String.valueOf(policy.burstCapacity()));
                headers.set(RedisRateLimiter.REPLENISH_RATE_HEADER, String.valueOf(policy.replenishRate()));
                if (decision.allowed()) {
                    return chain.filter(exchange);
                }
                meters.counter("quota.rejected", "policy", policyName).increment();
                headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds(policy, decision.remaining())));
                return problems.write(exchange, HttpStatus.TOO_MANY_REQUESTS,
                        "Quota for plan " + policyName + " exceeded.");
            });
        };
    }

    /**
     * The headers are simulated identity. In production, take the client from the validated token
     * or API key, because a caller can put any value into a header.
     */
    private String identity(ServerWebExchange exchange, KeySource source) {
        HttpHeaders headers = exchange.getRequest().getHeaders();
        return switch (source) {
            case CLIENT -> {
                String client = headers.getFirst("X-Client-Id");
                // Unknown clients are refused; otherwise each invented ID would get a fresh quota.
                yield client != null && properties.clients().containsKey(client) ? client : null;
            }
            case USER -> headers.getFirst("X-User-Id");
            case IP -> {
                InetSocketAddress address = properties.trustedProxyHops() > 0
                        ? XForwardedRemoteAddressResolver.maxTrustedIndex(properties.trustedProxyHops()).resolve(exchange)
                        : exchange.getRequest().getRemoteAddress();
                yield address == null ? null : address.getAddress().getHostAddress();
            }
        };
    }

    static long retryAfterSeconds(QuotaProperties.Policy policy, long remaining) {
        long missing = policy.requestedTokens() - remaining;
        return Math.max(1, Math.ceilDiv(missing, policy.replenishRate()));
    }

    /** Keeps raw identifiers and IP addresses out of Redis. */
    private static String hash(String identity) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
