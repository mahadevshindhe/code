package com.example.gateway.payment;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {

    private record Total(BigDecimal value, String currency) {
    }

    private record Order(Total total) {
    }

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentStore store;
    private final PaymentProvider provider;
    private final RestClient orders;

    public PaymentService(PaymentStore store, PaymentProvider provider, RestClient orderClient) {
        this.store = store;
        this.provider = provider;
        this.orders = orderClient;
    }

    Payment pay(Jwt token, String key, String orderId, BigDecimal amount, String currency) {
        String subject = token.getSubject();
        BigDecimal exact = amount.setScale(2); // "42.5" and "42.50" are the same request
        String hash = hash(orderId + "|" + exact.toPlainString() + "|" + currency);

        Optional<Payment> earlier = store.findByKey(subject, key);
        if (earlier.isPresent()) {
            return replay(earlier.get(), hash);
        }
        requireMatchingOrder(token, orderId, exact, currency);

        Payment payment = new Payment("p-" + UUID.randomUUID(), subject, key, hash, orderId, exact, currency,
                Payment.Status.PENDING, true);
        if (!store.insert(payment)) { // a parallel request with the same key was faster
            return replay(store.findByKey(subject, key).orElseThrow(), hash);
        }
        // The payment is stored before the provider is called. After a crash it can be reconciled.
        provider.charge(payment).ifPresentOrElse(
                status -> store.complete(payment.id(), status, "request"),
                () -> {
                    log.warn("Result of payment {} is unknown", payment.id());
                    store.markUnknown(payment.id());
                });
        return store.findOwned(payment.id(), subject).orElseThrow();
    }

    private static Payment replay(Payment earlier, String hash) {
        if (!earlier.requestHash().equals(hash)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "This Idempotency-Key was already used for a different payment.");
        }
        if (earlier.inProgress()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment is currently being processed.");
        }
        return earlier;
    }

    /** The client's amount is only a confirmation. The order decides what is owed, and by whom. */
    private void requireMatchingOrder(Jwt token, String orderId, BigDecimal amount, String currency) {
        Order order;
        try {
            order = orders.get().uri("/v2/orders/{id}", orderId)
                    .headers(headers -> headers.setBearerAuth(token.getTokenValue()))
                    .retrieve().body(Order.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "The order does not exist.");
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The order cannot be checked at the moment. No charge was made.", e);
        }
        if (order == null || order.total().value().compareTo(amount) != 0 || !order.total().currency().equals(currency)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "The amount does not match the order.");
        }
    }

    private static String hash(String request) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(request.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
