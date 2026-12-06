package com.designpatterns.structural.adapter.after;

/** Business code knows only the target interface. */
public class CheckoutService {

    private final PaymentProcessor processor;

    public CheckoutService(PaymentProcessor processor) {
        this.processor = processor;
    }

    public String checkout(double amount) {
        return processor.pay(amount);
    }
}
