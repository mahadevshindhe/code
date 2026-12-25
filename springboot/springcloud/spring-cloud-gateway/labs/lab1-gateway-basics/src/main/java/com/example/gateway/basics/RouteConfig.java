package com.example.gateway.basics;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class RouteConfig {

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder, RedisRateLimiter rateLimiter,
            @Value("${httpbin.uri}") String httpbin, @Value("${websocket.uri}") String websocket) {
        return builder.routes()
            // 1. Match on path
            .route("path_route", r -> r.path("/get")
                .uri(httpbin))
            // 2. Match on Host header
            .route("host_route", r -> r.host("*.myhost.org")
                .uri(httpbin))
            // 3. Rewrite the path before forwarding: /foo/get -> /get
            .route("rewrite_route", r -> r.host("*.rewrite.org")
                .filters(f -> f.rewritePath("/foo/(?<segment>.*)", "/${segment}"))
                .uri(httpbin))
            // 4. Circuit breaker, no fallback: a slow upstream becomes 504
            .route("circuitbreaker_route", r -> r.host("*.circuitbreaker.org")
                .filters(f -> f.circuitBreaker(c -> c.setName("slowcmd")))
                .uri(httpbin))
            // 5. Circuit breaker with a local fallback
            .route("circuitbreaker_fallback_route", r -> r.host("*.circuitbreakerfallback.org")
                .filters(f -> f.circuitBreaker(c -> c.setName("slowcmd-fallback")
                    .setFallbackUri("forward:/circuitbreakerfallback")))
                .uri(httpbin))
            // 6. Redis rate limiter, keyed by the authenticated user (see SecurityConfig)
            .route("limit_route", r -> r.host("*.limited.org").and().path("/anything/**")
                .filters(f -> f.requestRateLimiter(c -> c.setRateLimiter(rateLimiter)))
                .uri(httpbin))
            // 7. WebSocket proxying
            .route("websocket_route", r -> r.path("/echo")
                .uri(websocket))
            .build();
    }

    /** Refill 1 token per second, allow bursts of 2. */
    @Bean
    RedisRateLimiter redisRateLimiter() {
        return new RedisRateLimiter(1, 2);
    }

}
