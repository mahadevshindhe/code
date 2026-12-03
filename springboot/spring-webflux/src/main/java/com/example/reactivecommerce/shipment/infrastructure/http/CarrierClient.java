package com.example.reactivecommerce.shipment.infrastructure.http;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.platform.client.PartnerErrors;
import com.example.reactivecommerce.platform.client.PartnerWebClientFactory;
import com.example.reactivecommerce.shared.Money;
import com.example.reactivecommerce.shipment.application.CarrierGateway;

import reactor.core.publisher.Mono;

/** No retry here: the caller has a tight latency budget, and a retry would only spend it. */
@Component
class CarrierClient implements CarrierGateway {

    private static final String PARTNER = "carriers";

    record CarrierQuote(String carrier, BigDecimal amount, String currency, int transitDays) {
    }

    record Booking(String trackingNumber) {
    }

    private final WebClient http;

    CarrierClient(PartnerWebClientFactory clients) {
        this.http = clients.create(PARTNER);
    }

    @Override
    public Mono<Quote> quote(String carrier, int weightGrams) {
        return http.get().uri("/{carrier}/quote?weightGrams={w}", carrier, weightGrams)
                .retrieve()
                .bodyToMono(CarrierQuote.class)
                .map(q -> new Quote(q.carrier(), new Money(q.amount(), q.currency()), q.transitDays()))
                .onErrorMap(PartnerErrors.translate(PARTNER));
    }

    @Override
    public Mono<String> book(String carrier, java.util.UUID orderId) {
        return http.post().uri("/{carrier}/shipments", carrier)
                .header("Idempotency-Key", orderId.toString())
                .retrieve()
                .bodyToMono(Booking.class)
                .map(Booking::trackingNumber)
                .timeout(java.time.Duration.ofSeconds(2))
                .retryWhen(PartnerErrors.retryTransient()) // safe: idempotency key
                .onErrorMap(PartnerErrors.translate(PARTNER));
    }
}
