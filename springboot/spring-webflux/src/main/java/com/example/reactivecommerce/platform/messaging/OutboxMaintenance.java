package com.example.reactivecommerce.platform.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Outbox housekeeping, on its own timer:
 * <ul>
 *   <li><b>Backlog gauges</b>: {@code commerce.outbox.pending} (rows not yet published) and
 *       {@code commerce.outbox.oldest.age} (seconds the oldest of them has waited, the number to alert
 *       on: it grows when Kafka is down or the relay is stuck). They are refreshed here, NOT computed
 *       when the gauge is read: a gauge callback runs on the scrape thread (an event loop for
 *       {@code /actuator/prometheus}) and must never run a query.</li>
 *   <li><b>Retention</b>: published rows older than the retention period are deleted, at most
 *       {@code DELETE_BATCH} per statement, so a large backlog never becomes one long-locking delete.
 *       Safe on several instances at once: deleting a row twice is a no-op.</li>
 * </ul>
 */
@Component
class OutboxMaintenance implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxMaintenance.class);
    private static final int DELETE_BATCH = 1_000;

    private static final String BACKLOG = """
            SELECT count(*) AS pending, min(created_at) AS oldest FROM outbox_events WHERE published_at IS NULL""";

    private static final String DELETE_PUBLISHED = """
            DELETE FROM outbox_events WHERE id IN (
              SELECT id FROM outbox_events WHERE published_at < :cutoff LIMIT :limit)""";

    private final DatabaseClient db;
    private final Clock clock;
    private final Duration interval;
    private final Duration retention;
    private final AtomicLong pending = new AtomicLong();
    private final AtomicLong oldestAgeSeconds = new AtomicLong();
    private volatile Disposable loop;

    OutboxMaintenance(DatabaseClient db, Clock clock, MeterRegistry meters,
                      @Value("${messaging.outbox.maintenance.interval:30s}") Duration interval,
                      @Value("${messaging.outbox.retention:7d}") Duration retention) {
        this.db = db;
        this.clock = clock;
        this.interval = interval;
        this.retention = retention;
        Gauge.builder("commerce.outbox.pending", pending, AtomicLong::get)
                .description("Outbox rows not yet published to Kafka").register(meters);
        Gauge.builder("commerce.outbox.oldest.age", oldestAgeSeconds, AtomicLong::get)
                .description("Age of the oldest unpublished outbox row").baseUnit("seconds").register(meters);
    }

    /** One maintenance pass. Package-visible for tests: returns the number of rows deleted. */
    Mono<Long> runOnce() {
        return refreshBacklog().then(deletePublished(0L));
    }

    private Mono<Void> refreshBacklog() {
        return db.sql(BACKLOG)
                .map((row, meta) -> {
                    pending.set(row.get("pending", Long.class));
                    Instant oldest = row.get("oldest", Instant.class);
                    oldestAgeSeconds.set(oldest == null ? 0 : Duration.between(oldest, clock.instant()).toSeconds());
                    return true;
                })
                .one()
                .then();
    }

    /** Deletes in batches until a batch comes back short. */
    private Mono<Long> deletePublished(long deletedSoFar) {
        return db.sql(DELETE_PUBLISHED)
                .bind("cutoff", clock.instant().minus(retention))
                .bind("limit", DELETE_BATCH)
                .fetch().rowsUpdated()
                .flatMap(n -> n < DELETE_BATCH ? Mono.just(deletedSoFar + n) : deletePublished(deletedSoFar + n));
    }

    @Override
    public void start() {
        loop = Flux.interval(Duration.ZERO, interval)
                .onBackpressureDrop()
                .concatMap(_ -> runOnce()
                        .doOnNext(n -> {
                            if (n > 0) {
                                log.info("Outbox retention deleted {} published row(s)", n);
                            }
                        })
                        .onErrorResume(e -> {
                            log.warn("Outbox maintenance failed: {}", e.toString());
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
