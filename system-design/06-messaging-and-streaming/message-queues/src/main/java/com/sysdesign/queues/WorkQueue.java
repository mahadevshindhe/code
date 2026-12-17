package com.sysdesign.queues;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A point-to-point queue with SQS / JMS semantics. Each message goes to exactly one of the competing
 * consumers. A received message is hidden, not deleted: if it isn't acked before the visibility
 * timeout runs out it becomes visible again and is redelivered. After {@code maxReceives} deliveries
 * it moves to the dead-letter queue. Time is passed in explicitly so the behaviour is deterministic.
 */
public final class WorkQueue {

    public record Message(String id, String body, int receiveCount) {
    }

    /** A delivery: the message plus the receipt handle the consumer must use to ack it. */
    public record Delivery(Message message, long receipt, String consumer) {
    }

    private record InFlight(Message message, long invisibleUntil) {
    }

    private final String name;
    private final long visibilityTimeoutMs;
    private final int maxReceives;
    private final WorkQueue deadLetterQueue;
    private final Deque<Message> visible = new ArrayDeque<>();
    private final Map<Long, InFlight> inFlight = new HashMap<>();
    private long nextReceipt;

    public WorkQueue(String name, long visibilityTimeoutMs, int maxReceives, WorkQueue deadLetterQueue) {
        this.name = name;
        this.visibilityTimeoutMs = visibilityTimeoutMs;
        this.maxReceives = maxReceives;
        this.deadLetterQueue = deadLetterQueue;
    }

    /** A queue with no redrive policy (used as a DLQ or a simple subscription queue). */
    public WorkQueue(String name) {
        this(name, 30_000, Integer.MAX_VALUE, null);
    }

    public String name() {
        return name;
    }

    public void send(String id, String body) {
        visible.addLast(new Message(id, body, 0));
    }

    /** Hands the oldest visible message to {@code consumer} and hides it until {@code now + timeout}. */
    public Optional<Delivery> receive(String consumer, long now) {
        expire(now);
        Message m = visible.pollFirst();
        if (m == null) {
            return Optional.empty();
        }
        Message delivered = new Message(m.id(), m.body(), m.receiveCount() + 1);
        long receipt = ++nextReceipt;
        inFlight.put(receipt, new InFlight(delivered, now + visibilityTimeoutMs));
        return Optional.of(new Delivery(delivered, receipt, consumer));
    }

    /** Deletes the message. Returns false if the receipt is stale (the timeout ran out and it was redelivered). */
    public boolean ack(long receipt) {
        return inFlight.remove(receipt) != null;
    }

    /** Negative ack: make the message visible again at once (or dead-letter it if it has used its receives). */
    public void nack(long receipt) {
        InFlight f = inFlight.remove(receipt);
        if (f != null) {
            requeueOrDeadLetter(f.message());
        }
    }

    private void expire(long now) {
        var it = inFlight.values().iterator();
        while (it.hasNext()) {
            InFlight f = it.next();
            if (f.invisibleUntil() <= now) {
                it.remove();
                requeueOrDeadLetter(f.message());
            }
        }
    }

    private void requeueOrDeadLetter(Message m) {
        if (m.receiveCount() >= maxReceives && deadLetterQueue != null) {
            deadLetterQueue.visible.addLast(m);
        } else {
            visible.addFirst(m); // redelivered first, so order is roughly kept
        }
    }

    /** Visible messages: the "ApproximateNumberOfMessagesVisible" metric you autoscale consumers on. */
    public int depth() {
        return visible.size();
    }

    public int inFlightCount() {
        return inFlight.size();
    }
}
