package com.example.gateway.gateway;

import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;

/**
 * Reactive code changes threads, and a plain MDC value would stay behind or leak into another
 * request. Reactor copies this value from its context to the MDC around every operator.
 */
@Configuration
public class LoggingContext {

    static final String MDC_KEY = "correlation.id";

    public LoggingContext() {
        ContextRegistry.getInstance().registerThreadLocalAccessor(CorrelationIdFilter.ATTRIBUTE,
                () -> MDC.get(MDC_KEY), value -> MDC.put(MDC_KEY, value), () -> MDC.remove(MDC_KEY));
    }
}
