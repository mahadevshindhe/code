package com.example.reactivecommerce.inventory.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Reservation aggregate: one per order, with one line per product. R2DBC has no relationship
 * mapping, so the adapter loads the root and its lines with two queries and assembles this
 * record. That is the explicit and predictable alternative to JPA's lazy loading.
 */
public record Reservation(UUID id, UUID orderId, ReservationStatus status, List<Line> lines,
                          Long version, Instant createdAt, Instant updatedAt) {

    public enum ReservationStatus { ACTIVE, RELEASED, COMMITTED }

    public record Line(UUID productId, int quantity) {
        public Line {
            Objects.requireNonNull(productId, "productId");
            if (quantity <= 0) {
                throw new IllegalArgumentException("quantity must be positive");
            }
        }
    }

    public Reservation {
        Objects.requireNonNull(orderId, "orderId");
        Objects.requireNonNull(status, "status");
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("a reservation needs at least one line");
        }
        if (lines.stream().map(Line::productId).distinct().count() != lines.size()) {
            throw new IllegalArgumentException("duplicate product in reservation lines");
        }
        // Canonical order. The service reserves lines in this order, so concurrent reservations
        // touching the same products take row locks in the same sequence: no deadlocks.
        lines = lines.stream().sorted(Comparator.comparing(Line::productId)).toList();
    }

    public static Reservation create(UUID orderId, List<Line> lines, Instant now) {
        return new Reservation(null, orderId, ReservationStatus.ACTIVE, lines, null, now, now);
    }

    public Reservation release(Instant now) {
        return new Reservation(id, orderId, ReservationStatus.RELEASED, lines, version, createdAt, now);
    }
}
