package com.designpatterns.structural.adapter.after;

/** The adaptee: third-party code we cannot change. Amounts in cents, as strings. */
public class LegacyPaymentSystem {
    public String makePayment(String amountInCents, String currency) {
        return "LEGACY OK " + amountInCents + " " + currency;
    }
}
