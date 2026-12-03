package com.example.reactivecommerce.platform.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/**
 * Accepts or creates the correlation ID for every request, then writes it to the response
 * header, an exchange attribute and the Reactor Context.
 *
 * <p>Runs first, before the security filter chain, so that 401/403 responses carry the ID too.
 * The ID is put in the Reactor Context and not a ThreadLocal, because one request runs on several
 * threads. {@code contextWrite} is the last operator, so it applies to the whole chain above it.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String correlationId = CorrelationId.sanitizeOrGenerate(
                exchange.getRequest().getHeaders().getFirst(CorrelationId.HEADER));
        exchange.getAttributes().put(CorrelationId.CONTEXT_KEY, correlationId);
        exchange.getResponse().getHeaders().set(CorrelationId.HEADER, correlationId);
        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(CorrelationId.CONTEXT_KEY, correlationId));
    }
}
