package com.example.reactivecommerce.platform.messaging;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Transactional outbox, read side: polls unpublished rows and sends them to Kafka.
 *
 * <ul>
 *   <li><b>{@code FOR UPDATE SKIP LOCKED}</b>: several instances can run the relay. Each locks a
 *       different batch, and none waits for another.</li>
 *   <li><b>Send, then mark, in one transaction</b>: a crash after the send but before the commit
 *       republishes the batch. Delivery is at-least-once, and the consumers deduplicate by
 *       {@code eventId}.</li>
 *   <li><b>One batch at a time</b> ({@code onBackpressureDrop} plus {@code concatMap}): a slow batch
 *       skips ticks instead of piling up overlapping polls.</li>
 *   <li><b>Sequential sends</b> ({@code concatMap}, oldest first): keeps the per-order message order
 *       within one relay instance.</li>
 * </ul>
 * Kafka's producer API returns a CompletableFuture, which {@code Mono.fromFuture} bridges, but
 * {@code send()} is not fully non-blocking. See the scheduler comments in {@link #relayBatch()}.
 */
@Component
@ConditionalOnBooleanProperty(name = "messaging.outbox.relay.enabled", matchIfMissing = true)
class OutboxRelay implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 100;

    private static final String SELECT_BATCH = """
            SELECT id, topic, message_key, envelope, traceparent FROM outbox_events
             WHERE published_at IS NULL
             ORDER BY created_at
             LIMIT :limit
               FOR UPDATE SKIP LOCKED""";

    private static final String MARK_PUBLISHED = "UPDATE outbox_events SET published_at = :now WHERE id = ANY(:ids)";

    private record Row(UUID id, String topic, String key, String envelope, String traceparent) {
    }

    private final DatabaseClient db;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionalOperator transactional;
    private final Clock clock;
    private final Duration pollInterval;
    private final Tracer tracer;
    private final Propagator propagator;
    private volatile Disposable loop;

    OutboxRelay(DatabaseClient db, KafkaTemplate<String, String> kafka, TransactionalOperator transactional, Clock clock,
                @Value("${messaging.outbox.relay.poll-interval:200ms}") Duration pollInterval, Tracer tracer,
                Propagator propagator) {
        this.db = db;
        this.kafka = kafka;
        this.transactional = transactional;
        this.clock = clock;
        this.pollInterval = pollInterval;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    /** One poll: lock a batch, publish it, mark it. Package-visible for tests. */
    Mono<Integer> relayBatch() {
        return db.sql(SELECT_BATCH).bind("limit", BATCH_SIZE)
                .map((row, meta) -> new Row(row.get("id", UUID.class), row.get("topic", String.class),
                        row.get("message_key", String.class), row.get("envelope", String.class),
                        row.get("traceparent", String.class)))
                .all()
                .concatMap(r -> Mono.fromFuture(() -> send(r))
                        // send() itself can BLOCK (waiting for topic metadata, or for buffer space) for up to
                        // max.block.ms, so it must not run on an event loop: call it on boundedElastic...
                        .subscribeOn(Schedulers.boundedElastic())
                        // ...and leave the producer's I/O thread, which completes the future. Continuing on it
                        // meant the NEXT send() ran there and waited for metadata only that thread could fetch:
                        // a self-deadlock until max.block.ms (found by OrderFlowIT; see the blueprint risks)
                        .publishOn(Schedulers.parallel())
                        .timeout(Duration.ofSeconds(20))
                        .thenReturn(r.id()))
                .collectList()
                .flatMap(this::markPublished)
                .as(transactional::transactional);
    }

    /**
     * Sends inside a span whose parent is the trace that wrote the row, so the producer's "send" span,
     * and the consumer's "process" span after it, join the original request's trace. Without this,
     * every hop of the saga started a new, unconnected trace (seen in Tempo, Stage 8).
     */
    private CompletableFuture<?> send(Row r) {
        if (r.traceparent() == null) {
            return kafka.send(r.topic(), r.key(), r.envelope());
        }
        Span relay = propagator.extract(Map.of("traceparent", r.traceparent()), Map::get)
                .name("outbox relay " + r.topic())
                .start();
        try (Tracer.SpanInScope _ = tracer.withSpan(relay)) {
            return kafka.send(r.topic(), r.key(), r.envelope())
                    .whenComplete((_, error) -> {
                        if (error != null) {
                            relay.error(error);
                        }
                        relay.end();
                    });
        } catch (RuntimeException e) {
            relay.error(e);
            relay.end();
            throw e;
        }
    }

    private Mono<Integer> markPublished(List<UUID> ids) {
        if (ids.isEmpty()) {
            return Mono.just(0);
        }
        return db.sql(MARK_PUBLISHED).bind("now", clock.instant()).bind("ids", ids.toArray(UUID[]::new))
                .fetch().rowsUpdated()
                .thenReturn(ids.size());
    }

    @Override
    public void start() {
        loop = Flux.interval(pollInterval)
                .onBackpressureDrop()
                .concatMap(_ -> relayBatch()
                        .doOnNext(n -> {
                            if (n > 0) {
                                log.debug("Outbox relay published {} message(s)", n);
                            }
                        })
                        .onErrorResume(e -> {
                            // Rows stay unpublished and are retried on the next tick
                            log.warn("Outbox relay batch failed: {}", e.toString());
                            return Mono.empty();
                        }), 1)
                .subscribe();
    }

    @Override
    public void stop() {
        Disposable current = loop;
        if (current != null) {
            current.dispose();
        }
    }

    @Override
    public boolean isRunning() {
        Disposable current = loop;
        return current != null && !current.isDisposed();
    }
}
