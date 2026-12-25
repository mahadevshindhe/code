package com.example.gateway.payment;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentController {

    public record Payment(String id, String orderId, String status) {
    }

    public record CreatePayment(
            @NotBlank String orderId,
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String amount,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    private final FaultInjector faults;

    public PaymentController(FaultInjector faults) {
        this.faults = faults;
    }

    @PostMapping("/payments")
    ResponseEntity<Payment> create(@Valid @RequestBody CreatePayment request) {
        faults.apply();
        Payment payment = new Payment("p-" + UUID.randomUUID(), request.orderId(), "CAPTURED");
        return ResponseEntity.created(URI.create("/api/v1/payments/" + payment.id())).body(payment);
    }
}
