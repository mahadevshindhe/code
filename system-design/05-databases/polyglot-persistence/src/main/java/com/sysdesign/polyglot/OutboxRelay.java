package com.sysdesign.polyglot;

import java.util.List;
import java.util.function.Consumer;

/**
 * Polls the outbox and delivers each event to every downstream store, then deletes it. If delivery
 * fails the event stays and is retried; if the relay dies after delivering but before deleting, the
 * event is delivered again. That is at-least-once delivery, which is why consumers are idempotent.
 * In production: Debezium reading the WAL (CDC) into Kafka, or a scheduled poller.
 */
public final class OutboxRelay {

    private final OrderDb db;
    private final List<Consumer<OrderEvent>> consumers;

    public OutboxRelay(OrderDb db, List<Consumer<OrderEvent>> consumers) {
        this.db = db;
        this.consumers = List.copyOf(consumers);
    }

    /** Delivers what it can; stops at the first failure so per-order ordering is kept. Returns events published. */
    public int pollOnce() {
        return poll(false);
    }

    /** Delivers a batch, then "crashes" before marking anything published. */
    public int pollAndCrashBeforeMarking() {
        return poll(true);
    }

    private int poll(boolean crashBeforeMark) {
        int published = 0;
        for (OrderEvent e : db.unpublished(100)) {
            try {
                consumers.forEach(c -> c.accept(e));
            } catch (RuntimeException downstreamDown) {
                return published; // retried on the next poll
            }
            if (!crashBeforeMark) {
                db.markPublished(e.eventId());
                published++;
            }
        }
        return published;
    }
}
