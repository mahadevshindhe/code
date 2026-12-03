package com.example.reactivecommerce.order.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.example.reactivecommerce.shared.Money;

/**
 * Order aggregate. Its status is what the customer sees; the saga step records how far the
 * orchestration has got. They are separate because the customer only ever sees
 * PENDING, CONFIRMED or CANCELLED, while the saga goes through more steps.
 */
public record Order(UUID id, UUID customerId, String idempotencyKey, Status status, SagaStep sagaStep, List<Line> lines,
                    Money total, String carrier, String paymentReference, String trackingNumber, String failureReason,
                    Long version, Instant createdAt, Instant updatedAt) {

    public enum Status { PENDING, CONFIRMED, CANCELLED }

    public enum SagaStep { STARTED, AWAITING_INVENTORY, AWAITING_PAYMENT, AWAITING_SHIPMENT, COMPLETED, FAILED }

    public record Line(UUID productId, int quantity, Money unitPrice) {
        public Line {
            Objects.requireNonNull(productId, "productId");
            if (quantity <= 0) {
                throw new IllegalArgumentException("quantity must be positive");
            }
        }

        Money subtotal() {
            return unitPrice.multiply(quantity);
        }
    }

    public Order {
        lines = List.copyOf(lines);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("an order needs at least one line");
        }
        if (lines.stream().map(Line::productId).distinct().count() != lines.size()) {
            throw new IllegalArgumentException("each product may appear only once per order");
        }
    }

    public static Order place(UUID customerId, String idempotencyKey, List<Line> lines, String carrier, Instant now) {
        String currency = lines.getFirst().unitPrice().currency();
        if (lines.stream().anyMatch(l -> !l.unitPrice().currency().equals(currency))) {
            throw new IllegalArgumentException("all products of an order must be priced in the same currency");
        }
        Money total = lines.stream().map(Line::subtotal).reduce(new Money(BigDecimal.ZERO, currency), Money::add);
        return new Order(UUID.randomUUID(), customerId, idempotencyKey, Status.PENDING, SagaStep.STARTED, lines, total,
                carrier, null, null, null, null, now, now);
    }

    public Order advance(SagaStep step, Instant now) {
        return new Order(id, customerId, idempotencyKey, status, step, lines, total, carrier, paymentReference,
                trackingNumber, failureReason, version, createdAt, now);
    }

    public Order paymentAuthorized(String reference, Instant now) {
        return new Order(id, customerId, idempotencyKey, status, SagaStep.AWAITING_SHIPMENT, lines, total, carrier, reference,
                trackingNumber, failureReason, version, createdAt, now);
    }

    public Order confirm(String tracking, Instant now) {
        return new Order(id, customerId, idempotencyKey, Status.CONFIRMED, SagaStep.COMPLETED, lines, total, carrier,
                paymentReference, tracking, null, version, createdAt, now);
    }

    public Order cancel(String reason, Instant now) {
        return new Order(id, customerId, idempotencyKey, Status.CANCELLED, SagaStep.FAILED, lines, total, carrier,
                paymentReference, trackingNumber, reason, version, createdAt, now);
    }
}
