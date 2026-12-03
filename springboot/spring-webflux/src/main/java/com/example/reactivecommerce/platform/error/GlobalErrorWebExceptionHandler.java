package com.example.reactivecommerce.platform.error;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.reactive.result.view.ViewResolver;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;

import com.example.reactivecommerce.platform.error.RequestValidationException.Violation;
import com.example.reactivecommerce.platform.web.CorrelationId;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import reactor.core.publisher.Mono;

/**
 * The single place where a failed request becomes an HTTP response (ADR-008).
 *
 * <p>It is a {@link WebExceptionHandler}, not a {@code @RestControllerAdvice}. Advice only sees
 * errors from annotated controllers; this handler also sees functional routes and WebFilters, so
 * both programming models produce identical RFC 9457 bodies. It runs at order -2, ahead of Spring
 * Boot's {@code DefaultErrorWebExceptionHandler} (-1), which stays as the last fallback.
 *
 * <p>Every response carries {@code errorCode}, {@code correlationId} and, when tracing is active,
 * {@code traceId}. Unexpected exceptions never leak their message to the client.
 */
@Component
@Order(-2)
public class GlobalErrorWebExceptionHandler implements WebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalErrorWebExceptionHandler.class);

    private final ObjectProvider<Tracer> tracer;
    private final ServerResponse.Context responseContext;

    public GlobalErrorWebExceptionHandler(ServerCodecConfigurer codecs, ObjectProvider<Tracer> tracer) {
        this.tracer = tracer;
        this.responseContext = new ServerResponse.Context() {
            @Override
            public List<HttpMessageWriter<?>> messageWriters() {
                return codecs.getWriters();
            }

            @Override
            public List<ViewResolver> viewResolvers() {
                return List.of();
            }
        };
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex); // headers already sent (e.g. mid-stream SSE failure): nothing to rewrite
        }
        return Mono.just(ex)
                // handle() runs with ThreadLocals restored from the Reactor Context, so the current span is visible
                .<ProblemDetail>handle((error, sink) -> sink.next(toProblem(error, exchange)))
                .flatMap(problem -> ServerResponse.status(problem.getStatus())
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .headers(headers -> {
                            if (ex instanceof RateLimitedException limited) {
                                // RFC 9110: whole seconds, rounded up so a client never retries too early
                                headers.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, (limited.retryAfter().toMillis() + 999) / 1000)));
                            }
                        })
                        .bodyValue(problem))
                .flatMap(response -> response.writeTo(exchange, responseContext));
    }

    ProblemDetail toProblem(Throwable ex, ServerWebExchange exchange) {
        ProblemDetail problem = switch (ex) {
            case RequestValidationException e -> validationProblem(e.violations());
            case ApplicationException e -> problem(e.errorCode(), e.getMessage());
            case WebExchangeBindException e -> validationProblem(e.getFieldErrors().stream()
                    .map(fe -> new Violation(fe.getField(), fe.getDefaultMessage()))
                    .toList());
            // Deliberately vague: never reveal whether an account exists, or why exactly a token was rejected
            case BadCredentialsException _ -> problem(ErrorCode.AUTHENTICATION_REQUIRED, "Invalid username or password");
            case AuthenticationException _ -> problem(ErrorCode.AUTHENTICATION_REQUIRED, "A valid bearer token is required");
            case AccessDeniedException _ -> problem(ErrorCode.ACCESS_DENIED, "You are not allowed to perform this operation");
            case ErrorResponse e -> frameworkProblem(e);
            case DataIntegrityViolationException _, OptimisticLockingFailureException _ ->
                    problem(ErrorCode.CONFLICT, "The resource was modified concurrently or violates a uniqueness constraint");
            case TransientDataAccessException _, DataAccessResourceFailureException _ ->
                    problem(ErrorCode.DATABASE_UNAVAILABLE, "The database is temporarily unavailable");
            case TimeoutException _ -> problem(ErrorCode.UPSTREAM_TIMEOUT, "The operation timed out");
            default -> problem(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred");
        };
        problem.setInstance(URI.create(exchange.getRequest().getURI().getRawPath()));
        Object correlationId = exchange.getAttribute(CorrelationId.CONTEXT_KEY);
        if (correlationId != null) {
            problem.setProperty(CorrelationId.CONTEXT_KEY, correlationId);
        }
        Tracer currentTracer = tracer.getIfAvailable();
        Span span = currentTracer == null ? null : currentTracer.currentSpan();
        if (span != null) {
            problem.setProperty("traceId", span.context().traceId());
        }
        log(ex, problem, exchange);
        return problem;
    }

    private static ProblemDetail problem(ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setTitle(code.title());
        return withCode(problem, code);
    }

    private static ProblemDetail validationProblem(List<Violation> violations) {
        ProblemDetail problem = problem(ErrorCode.VALIDATION_FAILED, "Request has %d invalid field(s)".formatted(violations.size()));
        problem.setProperty("errors", violations);
        return problem;
    }

    /** Spring already builds a sensible ProblemDetail for routing/codec errors (404, 405, 415, bad JSON...). */
    private static ProblemDetail frameworkProblem(ErrorResponse ex) {
        return withCode(ex.getBody(), ErrorCode.forStatus(ex.getStatusCode().value()));
    }

    private static ProblemDetail withCode(ProblemDetail problem, ErrorCode code) {
        problem.setType(URI.create("urn:reactive-commerce:error:" + code.name().toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setProperty("errorCode", code.name());
        return problem;
    }

    private static void log(Throwable ex, ProblemDetail problem, ServerWebExchange exchange) {
        var request = exchange.getRequest();
        if (problem.getStatus() >= 500) {
            log.error("{} {} failed with {}", request.getMethod(), request.getURI().getRawPath(), problem.getStatus(), ex);
        } else {
            log.debug("{} {} rejected with {}: {}", request.getMethod(), request.getURI().getRawPath(), problem.getStatus(), ex.toString());
        }
    }
}
