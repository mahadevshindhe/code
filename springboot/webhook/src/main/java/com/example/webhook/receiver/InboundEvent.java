package com.example.webhook.receiver;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "inbound_event")
public class InboundEvent {

    public enum Status { RECEIVED, PROCESSED, FAILED }

    @Id
    private String eventId;
    private String eventType;
    private String payload;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Instant receivedAt;
    private Instant processedAt;
    private String lastError;

    protected InboundEvent() {
    }

    public void markProcessed(Instant now) {
        status = Status.PROCESSED;
        processedAt = now;
    }

    public void markFailed(Instant now, String error) {
        status = Status.FAILED;
        processedAt = now;
        lastError = error;
    }

    public String getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public Status getStatus() {
        return status;
    }
}
