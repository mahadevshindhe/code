package com.example.gateway.gateway;

import java.net.ConnectException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** What clients receive when a downstream call failed. Each answer states only what is known to be true. */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    private static final String RETRY_AFTER_SECONDS = "10";

    private final ProblemWriter problems;

    public FallbackController(ProblemWriter problems) {
        this.problems = problems;
    }

    /** Recommendations are optional, so an empty list is an acceptable answer if it is marked as degraded. */
    @RequestMapping("/recommendations")
    ResponseEntity<Map<String, Object>> recommendations(ServerWebExchange exchange) {
        causeOf(exchange);
        return ResponseEntity.ok().header("X-Degraded", "true").body(Map.of("items", List.of(), "degraded", true));
    }

    @RequestMapping("/orders")
    Mono<Void> orders(ServerWebExchange exchange) {
        if (isTimeout(causeOf(exchange))) {
            return problems.write(exchange, HttpStatus.GATEWAY_TIMEOUT, "The order service did not respond in time.");
        }
        return unavailable(exchange, "Orders are temporarily unavailable.");
    }

    /** "No charge was made" is stated only if the request demonstrably never left the gateway. */
    @RequestMapping("/payments")
    Mono<Void> payments(ServerWebExchange exchange) {
        Throwable cause = causeOf(exchange);
        if (wasNotSent(cause)) {
            return unavailable(exchange, "Payments are temporarily unavailable. No charge was made by this attempt.");
        }
        String unknown = "The outcome of the payment is unknown. Check its status before trying again.";
        return isTimeout(cause)
                ? problems.write(exchange, HttpStatus.GATEWAY_TIMEOUT, unknown)
                : unavailable(exchange, unknown);
    }

    private Mono<Void> unavailable(ServerWebExchange exchange, String detail) {
        exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
        return problems.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, detail);
    }

    /** The attribute exists only after an internal forward, so direct calls from outside get a 404. */
    private static Throwable causeOf(ServerWebExchange exchange) {
        Throwable cause = exchange.getAttribute(ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);
        if (cause == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return cause;
    }

    private static boolean wasNotSent(Throwable cause) {
        return cause instanceof CallNotPermittedException
                || cause instanceof BulkheadFullException
                || cause instanceof ConnectException;
    }

    private static boolean isTimeout(Throwable cause) {
        return cause instanceof TimeoutException // time limiter
                || cause instanceof ResponseStatusException status // response timeout of the route
                        && status.getStatusCode().value() == HttpStatus.GATEWAY_TIMEOUT.value();
    }
}
