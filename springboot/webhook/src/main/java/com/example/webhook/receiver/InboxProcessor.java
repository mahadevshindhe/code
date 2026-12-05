package com.example.webhook.receiver;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicReference;

import com.example.webhook.WebhookProperties;
import com.example.webhook.dispatcher.OutboxService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Asynchronous half of the receiver. Polling the inbox table (instead of an in-memory @Async queue)
 * means an acknowledged event survives a crash: it is still RECEIVED and gets picked up on restart.
 */
@Component
class InboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(InboxProcessor.class);

    private final InboundEventRepository repository;
    private final OutboxService outbox;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int batchSize;

    InboxProcessor(InboundEventRepository repository, OutboxService outbox, TransactionTemplate tx,
                   Clock clock, WebhookProperties props) {
        this.repository = repository;
        this.outbox = outbox;
        this.tx = tx;
        this.clock = clock;
        this.batchSize = props.inbound().batchSize();
    }

    @Scheduled(fixedDelayString = "${webhook.inbound.poll-interval-ms}")
    void drain() {
        for (int i = 0; i < batchSize && processNext(); i++) {
            // one transaction per event: a bad event cannot roll back its neighbours
        }
    }

    private boolean processNext() {
        AtomicReference<String> claimed = new AtomicReference<>();
        try {
            return Boolean.TRUE.equals(tx.execute(status -> repository.lockNextReceived()
                    .map(event -> {
                        claimed.set(event.getEventId());
                        handle(event);
                        event.markProcessed(clock.instant());
                        return true;
                    })
                    .orElse(false)));
        } catch (RuntimeException e) {
            if (claimed.get() == null) {
                throw e;
            }
            // Park the poison event so it does not block the queue forever; the cause stays in last_error.
            log.error("Inbound event {} failed", claimed.get(), e);
            tx.executeWithoutResult(status -> repository.findById(claimed.get())
                    .ifPresent(event -> event.markFailed(clock.instant(), e.toString())));
            return true;
        }
    }

    /**
     * The business effect of an inbound event. Here it is relayed to downstream subscribers through
     * the outbox, in the same transaction that marks it PROCESSED: both happen or neither does.
     */
    private void handle(InboundEvent event) {
        log.info("Processing inbound event {} ({})", event.getEventId(), event.getEventType());
        outbox.enqueue(event.getEventType(), event.getPayload());
    }
}
