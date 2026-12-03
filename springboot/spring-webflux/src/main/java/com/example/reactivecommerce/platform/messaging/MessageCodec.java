package com.example.reactivecommerce.platform.messaging;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.example.reactivecommerce.shared.events.CommerceMessage;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Kafka value format: a JSON envelope around the message. The envelope carries what every consumer
 * needs: an {@code eventId} for deduplication, a {@code type} for dispatch, and the
 * {@code correlationId} of the HTTP request that started it all, so logs stay connected across
 * asynchronous steps.
 */
@Component
public class MessageCodec {

    public record Envelope(UUID eventId, String type, UUID orderId, Instant occurredAt, String correlationId, JsonNode payload) {
    }

    public record Decoded(Envelope envelope, CommerceMessage message) {
    }

    /** Thrown for records that can never be processed: retrying is pointless, they go straight to the DLT. */
    public static class UnreadableMessageException extends RuntimeException {
        UnreadableMessageException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    // Built from the sealed interface: the type registry cannot drift from the message hierarchy
    private static final Map<String, Class<?>> TYPES = Arrays.stream(CommerceMessage.class.getPermittedSubclasses())
            .collect(Collectors.toUnmodifiableMap(Class::getSimpleName, Function.identity()));

    private final JsonMapper json;

    public MessageCodec(JsonMapper json) {
        this.json = json;
    }

    public Envelope wrap(CommerceMessage message, Instant now, String correlationId) {
        return new Envelope(UUID.randomUUID(), message.getClass().getSimpleName(), message.orderId(), now, correlationId,
                json.valueToTree(message));
    }

    public String write(Envelope envelope) {
        return json.writeValueAsString(envelope);
    }

    public Decoded read(String value) {
        try {
            Envelope envelope = json.readValue(value, Envelope.class);
            Class<?> type = envelope == null ? null : TYPES.get(envelope.type());
            if (type == null) {
                throw new UnreadableMessageException("Unknown message type: " + (envelope == null ? null : envelope.type()), null);
            }
            return new Decoded(envelope, (CommerceMessage) json.treeToValue(envelope.payload(), type));
        } catch (JacksonException e) {
            throw new UnreadableMessageException("Malformed message: " + e.getOriginalMessage(), e);
        }
    }
}
