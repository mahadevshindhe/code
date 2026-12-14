package com.example.shop.service;

import java.math.BigDecimal;

/** A remote service in the saga (topic 105). Throws PaymentDeclined when the charge fails. */
@FunctionalInterface
public interface PaymentGateway {
    void charge(long orderId, BigDecimal amount);

    class PaymentDeclined extends RuntimeException {
        public PaymentDeclined(String reason) { super(reason); }
    }
}
