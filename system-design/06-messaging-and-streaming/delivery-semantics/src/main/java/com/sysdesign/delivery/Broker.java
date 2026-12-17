package com.sysdesign.delivery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A single-partition log. With {@code idempotent} on it behaves like Kafka's idempotent producer
 * (enable.idempotence=true): each producer has an id and numbers its messages, and the broker drops a
 * retry whose sequence number it has already stored, while still acking it.
 */
public final class Broker {

    public record Message(String producerId, long seq, String payload) {
    }

    private final boolean idempotent;
    private final List<Message> log = new ArrayList<>();
    private final Map<String, Long> lastSeq = new HashMap<>();
    private long committedOffset;

    public Broker(boolean idempotent) {
        this.idempotent = idempotent;
    }

    /** Stores the message (unless it is a known duplicate) and returns true as the ack. */
    public boolean append(String producerId, long seq, String payload) {
        if (idempotent && seq <= lastSeq.getOrDefault(producerId, -1L)) {
            return true; // duplicate retry: already stored, ack again without appending
        }
        lastSeq.put(producerId, seq);
        log.add(new Message(producerId, seq, payload));
        return true;
    }

    public List<Message> log() {
        return log;
    }

    public long committedOffset() {
        return committedOffset;
    }

    public void commit(long offset) {
        committedOffset = offset;
    }
}
