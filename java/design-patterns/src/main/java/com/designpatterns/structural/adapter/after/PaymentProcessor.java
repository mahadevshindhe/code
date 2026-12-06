package com.designpatterns.structural.adapter.after;

import java.util.Locale;

/** The target interface the application wants to use. */
public interface PaymentProcessor {
    String pay(double amount);
}

class ModernPaymentGateway implements PaymentProcessor {
    @Override
    public String pay(double amount) {
        return String.format(Locale.ROOT, "Paid $%.2f", amount);
    }
}
