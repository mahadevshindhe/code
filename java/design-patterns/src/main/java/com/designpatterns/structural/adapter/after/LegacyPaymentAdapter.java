package com.designpatterns.structural.adapter.after;

/**
 * AFTER: the adapter makes the legacy system look like a {@link PaymentProcessor}.
 * All conversion lives here, in one place.
 */
public class LegacyPaymentAdapter implements PaymentProcessor {

    private final LegacyPaymentSystem legacy;

    public LegacyPaymentAdapter(LegacyPaymentSystem legacy) {
        this.legacy = legacy;
    }

    @Override
    public String pay(double amount) {
        long cents = Math.round(amount * 100);
        return legacy.makePayment(String.valueOf(cents), "USD");
    }
}
