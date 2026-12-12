package com.example.micrometer.payment;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * A custom ObservationHandler: plugs a third signal (logs) into the same instrumentation point.
 * Spring Boot registers every ObservationHandler bean with the ObservationRegistry.
 */
@Component
class SlowPaymentLoggingHandler implements ObservationHandler<PaymentContext> {

    private static final Logger log = LoggerFactory.getLogger(SlowPaymentLoggingHandler.class);
    private static final Duration THRESHOLD = Duration.ofMillis(100);
    private static final String START = "slowPayment.startNanos";

    @Override
    public void onStart(PaymentContext context) {
        context.put(START, System.nanoTime());
    }

    @Override
    public void onError(PaymentContext context) {
        log.warn("Payment failed method={} error={}", context.getMethod(), context.getError().getMessage());
    }

    @Override
    public void onStop(PaymentContext context) {
        Duration took = Duration.ofNanos(System.nanoTime() - context.<Long>getRequired(START));
        if (took.compareTo(THRESHOLD) > 0) {
            // runs AFTER the scope closed: MDC has no traceId here, read data from the context instead
            log.info("Slow payment method={} outcome={} took={}ms", context.getMethod(), context.getOutcome(), took.toMillis());
        }
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof PaymentContext;
    }
}
