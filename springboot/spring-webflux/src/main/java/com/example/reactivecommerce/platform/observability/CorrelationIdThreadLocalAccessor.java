package com.example.reactivecommerce.platform.observability;

import org.slf4j.MDC;

import com.example.reactivecommerce.platform.web.CorrelationId;

import io.micrometer.context.ThreadLocalAccessor;

/**
 * Bridges the Reactor Context key {@code correlationId} to the SLF4J MDC.
 *
 * <p>With {@code spring.reactor.context-propagation=auto}, Reactor calls {@link #setValue} before
 * each operator runs and {@link #setValue()} (reset) afterwards. Log lines therefore carry the
 * correlation ID on whichever thread the operator runs. Registered through
 * {@code META-INF/services/io.micrometer.context.ThreadLocalAccessor}, so it is active in every
 * context, tests included, with no Spring wiring.
 */
public final class CorrelationIdThreadLocalAccessor implements ThreadLocalAccessor<String> {

    @Override
    public Object key() {
        return CorrelationId.CONTEXT_KEY;
    }

    @Override
    public String getValue() {
        return MDC.get(CorrelationId.CONTEXT_KEY);
    }

    @Override
    public void setValue(String value) {
        MDC.put(CorrelationId.CONTEXT_KEY, value);
    }

    @Override
    public void setValue() {
        MDC.remove(CorrelationId.CONTEXT_KEY);
    }
}
