package com.example.webhook.dispatcher;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Append-only audit of every HTTP attempt, for debugging a subscriber's failures. */
@Entity
@Table(name = "delivery_attempt")
public class DeliveryAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID eventId;
    private int attemptNo;
    private Integer statusCode;
    private String error;
    private long durationMs;
    private Instant attemptedAt;

    protected DeliveryAttempt() {
    }

    DeliveryAttempt(UUID eventId, int attemptNo, DeliveryResult result, Instant attemptedAt) {
        this.eventId = eventId;
        this.attemptNo = attemptNo;
        this.statusCode = result.statusCode();
        this.error = result.error();
        this.durationMs = result.duration().toMillis();
        this.attemptedAt = attemptedAt;
    }

    public Integer getStatusCode() {
        return statusCode;
    }
}
