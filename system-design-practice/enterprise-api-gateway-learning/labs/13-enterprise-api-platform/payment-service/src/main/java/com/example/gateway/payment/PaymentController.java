package com.example.gateway.payment;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PaymentController {

    public record Money(
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String value,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    public record CreatePayment(@NotBlank String orderId, @NotNull @Valid Money amount) {
    }

    public record PaymentView(String id, String status, String orderId, Money amount) {

        static PaymentView of(Payment payment) {
            return new PaymentView(payment.id(), payment.status().name(), payment.orderId(),
                    new Money(payment.amount().toPlainString(), payment.currency()));
        }
    }

    private final PaymentService payments;
    private final PaymentStore store;

    public PaymentController(PaymentService payments, PaymentStore store) {
        this.payments = payments;
        this.store = store;
    }

    @PostMapping("/payments")
    ResponseEntity<PaymentView> pay(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9-]{8,64}") String key,
            @Valid @RequestBody CreatePayment request, @AuthenticationPrincipal Jwt token) {
        Payment payment = payments.pay(token, key, request.orderId(),
                new BigDecimal(request.amount().value()), request.amount().currency());
        // 202: accepted, but the result is unknown. The client polls the Location.
        HttpStatus status = payment.status() == Payment.Status.PENDING ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .location(URI.create("/api/v2/payments/" + payment.id()))
                .body(PaymentView.of(payment));
    }

    @GetMapping("/payments/{id}")
    PaymentView find(@PathVariable String id, @AuthenticationPrincipal Jwt token) {
        return store.findOwned(id, token.getSubject()).map(PaymentView::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found."));
    }

    @GetMapping("/settlements")
    List<PaymentStore.Settlement> settlements() {
        return store.settlements();
    }
}
