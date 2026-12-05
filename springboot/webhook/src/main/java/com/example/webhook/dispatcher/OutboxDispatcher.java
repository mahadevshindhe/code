package com.example.webhook.dispatcher;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.example.webhook.WebhookProperties;

import io.micrometer.core.instrument.MeterRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Claim due rows in a short transaction, send with no transaction open (an HTTP call must never
 * hold a DB connection or row lock), then record the outcome in a second short transaction.
 * Delivery is at-least-once: receivers must dedupe on X-Event-Id.
 */
@Component
class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);

    private final OutboundEventRepository events;
    private final DeliveryAttemptRepository attempts;
    private final WebhookClient client;
    private final RetryPolicy retryPolicy;
    private final TransactionTemplate tx;
    private final MeterRegistry meters;
    private final Clock clock;
    private final Duration lease;
    private final int batchSize;

    OutboxDispatcher(OutboundEventRepository events, DeliveryAttemptRepository attempts, WebhookClient client,
                     RetryPolicy retryPolicy, TransactionTemplate tx, MeterRegistry meters, Clock clock,
                     WebhookProperties props) {
        this.events = events;
        this.attempts = attempts;
        this.client = client;
        this.retryPolicy = retryPolicy;
        this.tx = tx;
        this.meters = meters;
        this.clock = clock;
        this.lease = props.outbound().lease();
        this.batchSize = props.outbound().batchSize();
    }

    @Scheduled(fixedDelayString = "${webhook.outbound.poll-interval-ms}")
    void dispatchDue() {
        List<OutboundEvent> claimed = tx.execute(status -> {
            Instant now = clock.instant();
            List<OutboundEvent> due = events.lockDue(now, batchSize);
            due.forEach(event -> event.lease(now.plus(lease)));
            return due;
        });
        // One slow subscriber must not delay the rest of the batch past its lease.
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            claimed.forEach(event -> pool.submit(() -> deliver(event)));
        }
    }

    private void deliver(OutboundEvent event) {
        DeliveryResult result = client.send(event);
        Instant now = clock.instant();
        int attemptNo = event.getAttempts() + 1;
        String outcome;
        if (result.isSuccess()) {
            event.delivered(result.statusCode(), now);
            outcome = "delivered";
        } else if (!retryPolicy.isRetryable(result)) {
            event.giveUp(OutboundEvent.Status.FAILED, result.statusCode(), result.error());
            outcome = "failed";
            log.warn("Event {} rejected permanently with {}", event.getId(), result.statusCode());
        } else if (retryPolicy.isExhausted(attemptNo)) {
            event.giveUp(OutboundEvent.Status.DEAD_LETTER, result.statusCode(), result.error());
            outcome = "dead_letter";
            log.warn("Event {} dead-lettered after {} attempts: {} {}", event.getId(), attemptNo,
                    result.statusCode(), result.error());
        } else {
            Duration delay = retryPolicy.backoff(attemptNo, result.retryAfter());
            event.retryAt(now.plus(delay), result.statusCode(), result.error());
            outcome = "retry_scheduled";
            log.info("Event {} attempt {} got {}; retrying in {}", event.getId(), attemptNo,
                    result.statusCode() != null ? result.statusCode() : result.error(), delay);
        }
        try {
            tx.executeWithoutResult(status -> {
                attempts.save(new DeliveryAttempt(event.getId(), attemptNo, result, now));
                events.save(event); // merge of the detached entity: @Version rejects a stale claim
            });
            meters.counter("webhook.outbound.deliveries", "outcome", outcome).increment();
        } catch (ObjectOptimisticLockingFailureException e) {
            log.warn("Event {} was re-claimed by another dispatcher after its lease expired", event.getId());
        } catch (RuntimeException e) {
            // The lease expires and the event is retried; the receiver dedupes the possible repeat.
            log.error("Could not record delivery of event {}", event.getId(), e);
        }
    }
}
