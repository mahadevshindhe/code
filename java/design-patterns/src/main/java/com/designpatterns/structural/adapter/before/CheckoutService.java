package com.designpatterns.structural.adapter.before;

import java.util.Locale;

/**
 * BEFORE: checkout talks to two incompatible payment APIs directly.
 * <ul>
 *   <li>Unit conversion (dollars to cents, string amounts) leaks into business code.</li>
 *   <li>The branching is repeated wherever a payment is made.</li>
 * </ul>
 */
public class CheckoutService {

    private final ModernPaymentGateway modern = new ModernPaymentGateway();
    private final LegacyPaymentSystem legacy = new LegacyPaymentSystem();

    public String checkout(String provider, double amount) {
        if ("modern".equals(provider)) {
            return modern.pay(amount);
        }
        if ("legacy".equals(provider)) {
            long cents = Math.round(amount * 100);
            return legacy.makePayment(String.valueOf(cents), "USD");
        }
        throw new IllegalArgumentException("Unknown provider: " + provider);
    }
}

class ModernPaymentGateway {
    String pay(double amount) {
        return String.format(Locale.ROOT, "Paid $%.2f", amount);
    }
}

/** Third-party code we cannot change: amounts in cents, as strings. */
class LegacyPaymentSystem {
    String makePayment(String amountInCents, String currency) {
        return "LEGACY OK " + amountInCents + " " + currency;
    }
}
