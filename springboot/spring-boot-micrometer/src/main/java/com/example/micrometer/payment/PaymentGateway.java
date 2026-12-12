package com.example.micrometer.payment;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationConvention;
import io.micrometer.observation.ObservationRegistry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Instrumented once with the Observation API. Depending on the handlers registered,
 * this single call produces a Timer (metrics), a span (tracing) and log lines.
 */
@Component
public class PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(PaymentGateway.class);

    static final BigDecimal DECLINE_ABOVE = new BigDecimal("1000");

    private final ObservationRegistry observationRegistry;
    private final @Nullable ObservationConvention<PaymentContext> customConvention;

    @Autowired
    public PaymentGateway(ObservationRegistry observationRegistry) {
        this(observationRegistry, null);
    }

    /** A caller may override the default convention, e.g. to rename the metric for a legacy dashboard. */
    PaymentGateway(ObservationRegistry observationRegistry, @Nullable ObservationConvention<PaymentContext> customConvention) {
        this.observationRegistry = observationRegistry;
        this.customConvention = customConvention;
    }

    public void charge(String method, BigDecimal amount) {
        PaymentContext context = new PaymentContext(method, amount);
        Observation.createNotStarted(customConvention, PaymentObservationConvention.INSTANCE, () -> context, observationRegistry)
                .observe(() -> callProvider(context)); // observe = start, scope, error capture, stop
    }

    private void callProvider(PaymentContext context) {
        log.info("Charging method={}", context.getMethod()); // inside the scope: log line carries traceId/spanId
        sleep(ThreadLocalRandom.current().nextLong(20, 120)); // simulated remote latency
        if (context.getAmount().compareTo(DECLINE_ABOVE) > 0) {
            context.setOutcome("declined"); // read by the convention when the observation stops
            throw new PaymentDeclinedException("Amount above limit: " + context.getAmount());
        }
        context.setOutcome("approved");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
