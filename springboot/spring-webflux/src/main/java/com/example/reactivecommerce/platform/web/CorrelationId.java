package com.example.reactivecommerce.platform.web;

import java.util.UUID;
import java.util.regex.Pattern;

import reactor.core.publisher.Mono;

/**
 * Correlation ID conventions shared by the inbound filter, outbound WebClient filters, Kafka
 * headers and the error model.
 *
 * <p>The ID travels in three places: the HTTP header {@value #HEADER}, the Reactor
 * {@link reactor.util.context.Context} under {@value #CONTEXT_KEY} (the source of truth in reactive
 * code), and the SLF4J MDC under the same key (for logging only, restored per operator by
 * automatic context propagation).
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String CONTEXT_KEY = "correlationId";

    // Trust boundary: a client-supplied value ends up in logs and response headers.
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private CorrelationId() {
    }

    /** Returns {@code candidate} if it is safe to propagate, otherwise a freshly generated ID. */
    public static String sanitizeOrGenerate(String candidate) {
        return candidate != null && SAFE.matcher(candidate).matches() ? candidate : UUID.randomUUID().toString();
    }

    /** The correlation ID of the current reactive pipeline, or empty outside a request. */
    public static Mono<String> current() {
        return Mono.deferContextual(ctx -> Mono.justOrEmpty(ctx.<String>getOrEmpty(CONTEXT_KEY)));
    }
}
