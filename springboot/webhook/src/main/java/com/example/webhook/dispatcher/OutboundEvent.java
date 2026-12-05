package com.example.webhook.dispatcher;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "outbound_event")
public class OutboundEvent {

    /** FAILED = receiver rejected it permanently (4xx); DEAD_LETTER = retries exhausted. */
    public enum Status { PENDING, DELIVERED, FAILED, DEAD_LETTER }

    @Id
    private UUID id;
    private String eventType;
    private String targetUrl;
    private String payload;
    @Enumerated(EnumType.STRING)
    private Status status;
    private int attempts;
    private Instant nextAttemptAt;
    private Integer lastStatusCode;
    private String lastError;
    private Instant createdAt;
    private Instant deliveredAt;
    // Detects a second dispatcher re-claiming this row after our lease expired mid-send.
    @Version
    private Long version; // null until persisted, which also tells Spring Data the row is new

    protected OutboundEvent() {
    }

    OutboundEvent(UUID id, String eventType, String targetUrl, String payload, Instant now) {
        this.id = id;
        this.eventType = eventType;
        this.targetUrl = targetUrl;
        this.payload = payload;
        this.status = Status.PENDING;
        this.nextAttemptAt = now;
        this.createdAt = now;
    }

    /** Hide the row from other pollers until the lease ends; if we crash it becomes due again. */
    void lease(Instant until) {
        nextAttemptAt = until;
    }

    void delivered(int statusCode, Instant now) {
        record(statusCode, null);
        status = Status.DELIVERED;
        deliveredAt = now;
    }

    void retryAt(Instant next, Integer statusCode, String error) {
        record(statusCode, error);
        nextAttemptAt = next;
    }

    void giveUp(Status terminal, Integer statusCode, String error) {
        record(statusCode, error);
        status = terminal;
    }

    private void record(Integer statusCode, String error) {
        attempts++;
        lastStatusCode = statusCode;
        lastError = error;
    }

    public UUID getId() {
        return id;
    }

    public String getTargetUrl() {
        return targetUrl;
    }

    public String getPayload() {
        return payload;
    }

    public Status getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Integer getLastStatusCode() {
        return lastStatusCode;
    }
}
