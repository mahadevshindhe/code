package com.example.gateway.gateway;

import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Maps failures inside the gateway to problem details. Upstream 4xx and 5xx responses never get here. */
@Component
@Order(-2) // before Spring Boot's default handler (-1)
public class ProblemDetailsExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemDetailsExceptionHandler.class);

    private final ProblemWriter problems;

    public ProblemDetailsExceptionHandler(ProblemWriter problems) {
        this.problems = problems;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable failure) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(failure);
        }
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        String routeId = route == null ? "requested" : route.getId();
        HttpStatus status = statusOf(failure);
        // The cause belongs in the log only: exception texts contain host names.
        log.warn("Gateway error {} on route {}: {}", status.value(), routeId, failure.toString());
        return problems.write(exchange, status, detail(status, routeId));
    }

    private static HttpStatus statusOf(Throwable failure) {
        if (failure instanceof ErrorResponse response) { // includes the gateway's response timeout (504)
            return HttpStatus.valueOf(response.getStatusCode().value());
        }
        // Libraries wrap connection errors, for example when the signing keys cannot be fetched.
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof UnknownHostException) {
                return HttpStatus.SERVICE_UNAVAILABLE;
            }
        }
        if (failure instanceof AuthenticationServiceException) { // signing keys cannot be fetched
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        return failure instanceof IOException ? HttpStatus.BAD_GATEWAY : HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private static String detail(HttpStatus status, String routeId) {
        return switch (status) {
            case NOT_FOUND -> "No route matches this request.";
            case BAD_GATEWAY -> "The " + routeId + " service closed the connection.";
            case SERVICE_UNAVAILABLE -> "The " + routeId + " service is unavailable.";
            case GATEWAY_TIMEOUT -> "The " + routeId + " service did not respond in time.";
            default -> status.is5xxServerError() ? "Unexpected gateway error." : status.getReasonPhrase();
        };
    }
}
