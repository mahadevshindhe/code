package com.example.micrometer.payment;

import io.micrometer.common.KeyValues;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationConvention;

/**
 * Decides the name and tags of the payment observation, apart from the code that is observed.
 * Low-cardinality key values become metric tags AND span attributes.
 * High-cardinality key values become span attributes only (never metric tags).
 */
public class PaymentObservationConvention implements ObservationConvention<PaymentContext> {

    public static final PaymentObservationConvention INSTANCE = new PaymentObservationConvention();

    @Override
    public String getName() {
        return "payment.charge"; // Prometheus: payment_charge_seconds_*
    }

    @Override
    public String getContextualName(PaymentContext context) {
        return "charge " + context.getMethod(); // span name
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(PaymentContext context) {
        return KeyValues.of("payment.method", context.getMethod(), "outcome", context.getOutcome());
    }

    @Override
    public KeyValues getHighCardinalityKeyValues(PaymentContext context) {
        return KeyValues.of("payment.amount", context.getAmount().toPlainString());
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof PaymentContext;
    }
}
