package com.example.gateway.payment;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** External provider. Our payment ID is its reference, so a result can be looked up later. */
@Component
public class PaymentProvider {

    private record Charge(Payment.Status status) {
    }

    private final RestClient client;

    public PaymentProvider(RestClient providerClient) {
        this.client = providerClient;
    }

    /** @return the result, or empty if it is unknown (timeout, connection error or provider error) */
    Optional<Payment.Status> charge(Payment payment) {
        try {
            Charge charge = client.post().uri("/charges").body(Map.of(
                    "reference", payment.id(),
                    "amount", payment.amount().toPlainString(),
                    "currency", payment.currency())).retrieve().body(Charge.class);
            return finalStatus(charge);
        } catch (RestClientException e) {
            // Even a 5xx does not prove that no money was moved.
            return Optional.empty();
        }
    }

    /** @return the result, FAILED if the provider has never seen the charge, or empty if still unknown */
    Optional<Payment.Status> lookUp(Payment payment) {
        try {
            return finalStatus(client.get().uri("/charges/{reference}", payment.id()).retrieve().body(Charge.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.of(Payment.Status.FAILED);
        } catch (RestClientException e) {
            return Optional.empty();
        }
    }

    private static Optional<Payment.Status> finalStatus(Charge charge) {
        return Optional.ofNullable(charge).map(Charge::status).filter(status -> status != Payment.Status.PENDING);
    }
}
