package com.example.reactivecommerce.platform.messaging;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.platform.web.CorrelationId;
import com.example.reactivecommerce.shared.events.CommerceMessage;
import com.example.reactivecommerce.shared.events.Topics;

import io.micrometer.context.ContextSnapshot;
import io.micrometer.context.ContextSnapshotFactory;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Transactional outbox, write side. {@link #append} must run inside the caller's R2DBC
 * transaction. The DatabaseClient finds that transaction in the Reactor Context, so the state
 * change and the message commit or roll back together. That removes the dual-write problem
 * (DB committed, Kafka send failed, or the reverse) without a distributed transaction.
 */
@Component
public class Outbox {

    private static final String INSERT = """
            INSERT INTO outbox_events (id, topic, message_key, event_type, envelope, created_at, traceparent)
            VALUES (:id, :topic, :key, :type, :envelope, :createdAt, :traceparent)""";

    private static final ContextSnapshotFactory SNAPSHOTS = ContextSnapshotFactory.builder().build();

    private final DatabaseClient db;
    private final MessageCodec codec;
    private final Clock clock;
    private final Tracer tracer;
    private final Propagator propagator;

    public Outbox(DatabaseClient db, MessageCodec codec, Clock clock, Tracer tracer, Propagator propagator) {
        this.db = db;
        this.codec = codec;
        this.clock = clock;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    public Mono<Void> append(CommerceMessage message) {
        return Mono.zip(CorrelationId.current().defaultIfEmpty("none"), currentTraceparent().defaultIfEmpty(""))
                .flatMap(t -> {
                    MessageCodec.Envelope envelope = codec.wrap(message, clock.instant(), t.getT1());
                    var insert = db.sql(INSERT)
                            .bind("id", envelope.eventId())
                            .bind("topic", Topics.of(message))
                            .bind("key", message.orderId().toString())
                            .bind("type", envelope.type())
                            .bind("envelope", codec.write(envelope))
                            .bind("createdAt", envelope.occurredAt());
                    insert = t.getT2().isEmpty() ? insert.bindNull("traceparent", String.class) : insert.bind("traceparent", t.getT2());
                    return insert.then();
                });
    }

    /**
     * The current span as a W3C {@code traceparent}. Read from the Reactor Context, not from
     * ThreadLocals: by the time an outbox row is written the chain has usually hopped threads, and only
     * the subscriber Context still holds the request's (or listener's) observation.
     */
    private Mono<String> currentTraceparent() {
        return Mono.deferContextual(ctx -> {
            try (ContextSnapshot.Scope _ = SNAPSHOTS.setThreadLocalsFrom(ctx)) {
                Span span = tracer.currentSpan();
                if (span == null) {
                    return Mono.empty();
                }
                Map<String, String> carrier = new HashMap<>();
                propagator.inject(span.context(), carrier, Map::put);
                return Mono.justOrEmpty(carrier.get("traceparent"));
            }
        });
    }

    public Mono<Void> appendAll(CommerceMessage... messages) {
        return Flux.fromArray(messages).concatMap(this::append).then();
    }
}
