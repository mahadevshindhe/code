package com.example.webhook.dispatcher;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import com.example.webhook.WebhookProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Transactional outbox: callers enqueue inside their own transaction; the dispatcher sends later. */
@Service
public class OutboxService {

    private final OutboundEventRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String targetUrl;

    OutboxService(OutboundEventRepository repository, ObjectMapper objectMapper, Clock clock, WebhookProperties props) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.targetUrl = props.outbound().targetUrl();
    }

    // MANDATORY: enqueuing outside a business transaction would defeat the point of an outbox.
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID enqueue(String eventType, String dataJson) {
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        ObjectNode envelope = objectMapper.createObjectNode()
                .put("id", id.toString())
                .put("type", eventType)
                .put("createdAt", now.toString());
        try {
            envelope.set("data", objectMapper.readTree(dataJson));
            repository.save(new OutboundEvent(id, eventType, targetUrl, objectMapper.writeValueAsString(envelope), now));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("event data is not valid JSON", e);
        }
        return id;
    }
}
