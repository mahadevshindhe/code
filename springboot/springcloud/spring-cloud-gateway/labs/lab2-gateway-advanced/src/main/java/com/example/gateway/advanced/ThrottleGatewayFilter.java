package com.example.gateway.advanced;

import java.time.Duration;

import io.github.bucket4j.Bucket;
import reactor.core.publisher.Mono;

import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;

/** Custom filter: answers 429 when the token bucket is empty. */
// shortcut: one in-memory bucket for all callers of a route, use RequestRateLimiter for per-user or multi-node limits
class ThrottleGatewayFilter implements GatewayFilter {

    private final Bucket bucket;

    ThrottleGatewayFilter(long capacity, long refillTokens, Duration refillPeriod) {
        this.bucket = Bucket.builder()
            .addLimit(limit -> limit.capacity(capacity).refillIntervally(refillTokens, refillPeriod))
            .build();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (bucket.tryConsume(1)) {
            return chain.filter(exchange);
        }
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        return exchange.getResponse().setComplete();
    }

}
