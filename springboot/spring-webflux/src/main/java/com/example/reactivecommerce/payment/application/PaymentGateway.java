package com.example.reactivecommerce.payment.application;

import java.util.UUID;

import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.Mono;

/** Outbound port to the external payment service provider. */
public interface PaymentGateway {

    /** A decline is a normal outcome (a value), not an error. Errors mean the gateway could not decide. */
    record Authorization(boolean approved, String reference, String declineReason) {
    }

    Mono<Authorization> authorize(UUID orderId, Money amount);

    Mono<Void> voidAuthorization(String reference);
}
