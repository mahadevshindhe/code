package com.example.reactivecommerce.platform.messaging;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;

import reactor.core.publisher.Mono;

/**
 * Idempotent consumer. Kafka plus the outbox give at-least-once delivery, so every handler must
 * tolerate duplicates. The {@code processed_events} row is inserted in the SAME transaction as
 * the handler's effect:
 * <ul>
 *   <li>first delivery: the row is inserted, the effect runs, and both commit together</li>
 *   <li>redelivery: the insert affects 0 rows (ON CONFLICT DO NOTHING), and the effect is skipped</li>
 *   <li>the effect fails: everything rolls back, including the row, so a retry runs the effect again</li>
 * </ul>
 */
@Component
public class IdempotentHandler {

    private static final Logger log = LoggerFactory.getLogger(IdempotentHandler.class);

    private static final String MARK = """
            INSERT INTO processed_events (consumer, event_id, processed_at) VALUES (:consumer, :eventId, :now)
            ON CONFLICT DO NOTHING""";

    private final DatabaseClient db;
    private final TransactionalOperator transactional;
    private final Clock clock;

    public IdempotentHandler(DatabaseClient db, TransactionalOperator transactional, Clock clock) {
        this.db = db;
        this.transactional = transactional;
        this.clock = clock;
    }

    public Mono<Void> once(String consumer, MessageCodec.Envelope envelope, Mono<Void> effect) {
        return db.sql(MARK).bind("consumer", consumer).bind("eventId", envelope.eventId()).bind("now", clock.instant())
                .fetch().rowsUpdated()
                .flatMap(inserted -> {
                    if (inserted == 0) {
                        log.info("{} skipped duplicate {} {}", consumer, envelope.type(), envelope.eventId());
                        return Mono.<Void>empty();
                    }
                    return effect;
                })
                .as(transactional::transactional);
    }
}
