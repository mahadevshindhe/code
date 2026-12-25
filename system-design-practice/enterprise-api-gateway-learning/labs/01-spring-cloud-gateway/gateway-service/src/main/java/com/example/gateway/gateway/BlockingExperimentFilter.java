package com.example.gateway.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Exercise 6: a deliberate mistake. Sleeping blocks an event-loop thread, and with it every
 * connection that thread serves. Active only with SPRING_PROFILES_ACTIVE=blocking-experiment.
 */
@Component
@Profile("blocking-experiment")
public class BlockingExperimentFilter implements GlobalFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return chain.filter(exchange);
    }
}
