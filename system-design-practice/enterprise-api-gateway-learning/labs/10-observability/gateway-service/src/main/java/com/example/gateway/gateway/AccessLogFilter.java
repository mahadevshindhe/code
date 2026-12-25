package com.example.gateway.gateway;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/** One log line per request. Path, query and headers are left out, because they can contain personal data. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1) // after CorrelationIdFilter
public class AccessLogFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger("access");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long start = System.nanoTime();
        // Before the commit the status is final, also for errors that were handled outside the filter chain.
        exchange.getResponse().beforeCommit(() -> Mono.fromRunnable(() -> write(exchange, start)));
        return chain.filter(exchange);
    }

    private static void write(ServerWebExchange exchange, long start) {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        HttpStatusCode status = exchange.getResponse().getStatusCode();
        try (var ignored = MDC.putCloseable(LoggingContext.MDC_KEY, exchange.getAttribute(CorrelationIdFilter.ATTRIBUTE))) {
            log.atInfo()
                    .addKeyValue("route.id", route == null ? "none" : route.getId())
                    .addKeyValue("http.request.method", exchange.getRequest().getMethod().name())
                    .addKeyValue("http.response.status_code", status == null ? 200 : status.value())
                    .addKeyValue("event.duration_ms", Duration.ofNanos(System.nanoTime() - start).toMillis())
                    .log("request completed");
        }
    }
}
