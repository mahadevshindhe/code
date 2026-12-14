package com.example.shop.service;

import com.example.shop.domain.OutboxEvent;
import com.example.shop.repo.OutboxRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Consumer;

/**
 * Polling publisher (topic 104). In production a @Scheduled method calls publishBatch with a Kafka sink,
 * or Debezium reads the outbox from the binlog instead. Publishing happens before the commit, so delivery is
 * at-least-once: consumers must be idempotent (see CustomerStatsProjector).
 */
@Component
public class OutboxRelay {
    private final OutboxRepository outbox;

    public OutboxRelay(OutboxRepository outbox) { this.outbox = outbox; }

    @Transactional
    public int publishBatch(int max, Consumer<OutboxEvent> sink) {
        List<OutboxEvent> batch = outbox.lockUnpublished(max);    // FOR UPDATE SKIP LOCKED
        for (OutboxEvent event : batch) {
            sink.accept(event);
            event.markPublished();
        }
        return batch.size();
    }
}
