package com.example.webhook.receiver;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Verify, dedupe, persist, acknowledge. No business logic runs on the request thread: the
 * InboxProcessor picks the row up, so the sender gets its 202 in milliseconds.
 */
@RestController
public class WebhookReceiverController {

    static final int MAX_PAYLOAD_BYTES = 256 * 1024;

    private final SignatureVerifier verifier;
    private final InboundEventRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    WebhookReceiverController(SignatureVerifier verifier, InboundEventRepository repository,
                              ObjectMapper objectMapper, Clock clock) {
        this.verifier = verifier;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    // byte[] not a DTO: the HMAC covers the exact bytes received, before any JSON re-serialisation.
    @PostMapping(path = "/webhooks/events", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<String, String>> receive(
            @RequestHeader(name = "X-Event-Id", required = false) String eventId,
            @RequestHeader(name = "X-Timestamp", required = false) String timestamp,
            @RequestHeader(name = "X-Signature-256", required = false) String signature,
            @RequestBody byte[] body) {

        if (body.length > MAX_PAYLOAD_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        }
        verifier.verify(eventId, timestamp, signature, body);
        if (eventId.isBlank() || eventId.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Event-Id must be 1-200 characters");
        }

        String payload = new String(body, StandardCharsets.UTF_8);
        JsonNode type;
        try {
            type = objectMapper.readTree(payload).path("type");
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "body is not valid JSON");
        }
        if (!type.isTextual() || type.asText().isBlank() || type.asText().length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "body needs a string \"type\" field");
        }

        if (repository.insertIfAbsent(eventId, type.asText(), payload, clock.instant()) == 0) {
            // 200, not 409: the sender's retry succeeded from its point of view, so it must stop retrying.
            return ResponseEntity.ok(Map.of("eventId", eventId, "status", "duplicate"));
        }
        return ResponseEntity.accepted().body(Map.of("eventId", eventId, "status", "accepted"));
    }
}
