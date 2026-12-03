package com.example.reactivecommerce.shipment.application;

import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.Mono;

/** Outbound port to the carriers' rate APIs. */
public interface CarrierGateway {

    record Quote(String carrier, Money price, int transitDays) {
    }

    Mono<Quote> quote(String carrier, int weightGrams);

    /** Books a shipment; returns the carrier's tracking number. Idempotent per order at the carrier. */
    Mono<String> book(String carrier, java.util.UUID orderId);
}
