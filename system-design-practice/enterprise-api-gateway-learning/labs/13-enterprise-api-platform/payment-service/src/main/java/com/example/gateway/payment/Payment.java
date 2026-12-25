package com.example.gateway.payment;

import java.math.BigDecimal;

public record Payment(
        String id,
        String subject,
        String idempotencyKey,
        String requestHash,
        String orderId,
        BigDecimal amount,
        String currency,
        Status status,
        boolean inProgress) {

    /** PENDING: the result is not known (yet). FAILED: the provider never received the charge. */
    public enum Status { PENDING, CAPTURED, DECLINED, FAILED }
}
