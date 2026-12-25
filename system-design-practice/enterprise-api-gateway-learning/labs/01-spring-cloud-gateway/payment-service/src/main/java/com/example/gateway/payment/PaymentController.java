package com.example.gateway.payment;

import java.net.URI;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/payments")
public class PaymentController {

    public record Payment(String id, String orderId, String status, String amount, String currency) {
    }

    public record CreatePayment(
            @NotBlank String orderId,
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String amount,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    private final Map<String, Payment> payments = new ConcurrentHashMap<>(Map.of(
            "p-1", new Payment("p-1", "1001", "CAPTURED", "42.50", "GBP")));

    @GetMapping("/{id}")
    Payment find(@PathVariable String id) {
        Payment payment = payments.get(id);
        if (payment == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found.");
        }
        return payment;
    }

    /** Not idempotent: a repeated call creates a second payment. Lab 13 solves this. */
    @PostMapping
    ResponseEntity<Payment> create(@Valid @RequestBody CreatePayment request) {
        String id = "p-" + UUID.randomUUID();
        Payment payment = new Payment(id, request.orderId(), "CAPTURED", request.amount(), request.currency());
        payments.put(id, payment);
        return ResponseEntity.created(URI.create("/payments/" + id)).body(payment);
    }
}
