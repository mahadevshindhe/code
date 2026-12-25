package com.example.gateway.gateway;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Target of internal forwards. SecurityConfig denies /fallback/** to every external caller. */
@RestController
public class FallbackController {

    private final ProblemWriter problems;

    public FallbackController(ProblemWriter problems) {
        this.problems = problems;
    }

    @RequestMapping("/fallback/{route}")
    Mono<Void> fallback(@PathVariable String route, ServerWebExchange exchange) {
        Throwable cause = exchange.getAttribute(ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);
        if (cause == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        boolean timeout = cause instanceof TimeoutException
                || cause instanceof ResponseStatusException status
                        && status.getStatusCode().value() == HttpStatus.GATEWAY_TIMEOUT.value();
        if (!timeout) {
            exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, "10");
        }
        return problems.write(exchange, timeout ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.SERVICE_UNAVAILABLE,
                route.equals("payments") ? paymentDetail(cause) : "This function is temporarily unavailable.");
    }

    /** Never claims that a payment failed if it might have been processed. */
    private static String paymentDetail(Throwable cause) {
        boolean notSent = cause instanceof CallNotPermittedException || cause instanceof BulkheadFullException
                || cause instanceof ConnectException;
        return notSent ? "Payments are temporarily unavailable. No charge was made by this attempt."
                : "The outcome of the payment is unknown. Repeat the request with the same Idempotency-Key.";
    }
}
