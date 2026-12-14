package com.architect.api;

public interface PaymentGateway {
    String authorize(String transactionId, long amountCents);
}
