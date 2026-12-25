package com.example.gateway.gateway;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

@Configuration
public class RateLimitConfig {

    /** Simulated identity, as in Lab 03. All anonymous callers share one bucket. */
    @Bean
    KeyResolver clientKeyResolver() {
        return exchange -> {
            String client = exchange.getRequest().getHeaders().getFirst("X-Client-Id");
            return Mono.just(client == null || client.isBlank() ? "anonymous" : client);
        };
    }
}
