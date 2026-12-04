package com.examples.interview;

import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.LongAdder;

/**
 * High-contention telemetry counters with {@link LongAdder} and bounded virtual-thread
 * concurrency.
 *
 * <p><b>Interview problem:</b> ingest concurrent telemetry events on virtual threads, limit how
 * many calls reach the downstream system at once with a {@link Semaphore}, and count events
 * with {@link LongAdder} instead of a single {@code AtomicLong} under heavy write contention.
 *
 * <p><b>Approach:</b>
 * <ul>
 *   <li>Virtual threads are cheap, so there can be thousands of them. The semaphore, not the
 *       thread count, is what protects the downstream system.</li>
 *   <li>{@link Semaphore#tryAcquire()} does not wait: when every permit is taken, the event is
 *       rejected at once (load shedding) instead of queuing up.</li>
 *   <li>{@link LongAdder} spreads increments over several cells, so many threads can write
 *       without retrying on one contended value. Reading the total is slower, which suits a
 *       counter that is written often and read rarely.</li>
 * </ul>
 *
 * <p>Run with: {@code java TelemetryIngestor.java}
 */
public class TelemetryIngestor {

    /** Events that passed validation and were sent downstream. */
    private final LongAdder acceptedEvents = new LongAdder();
    /** Events dropped because no permit was free or the payload was blank. */
    private final LongAdder rejectedEvents = new LongAdder();
    /** Caps the number of downstream calls in flight at once. */
    private final Semaphore downstreamPermits;

    /**
     * @param maxConcurrentDownstreamCalls most downstream calls allowed in flight at once
     */
    public TelemetryIngestor(int maxConcurrentDownstreamCalls) {
        this.downstreamPermits = new Semaphore(maxConcurrentDownstreamCalls);
    }

    /**
     * Ingests one event, or rejects it without waiting if the downstream system is at capacity.
     *
     * <p>The event counts as rejected if no permit is free or the payload is blank; otherwise it
     * counts as accepted. The permit is always released, even when validation fails.
     *
     * @param payload event body; a blank payload is rejected
     * @throws InterruptedException if the thread is interrupted during the downstream call; the
     *                              event is then counted as neither accepted nor rejected
     */
    public void ingest(String payload) throws InterruptedException {
        if (!downstreamPermits.tryAcquire()) {
            rejectedEvents.increment();
            return;
        }
        try {
            // Simulate non-blocking sleep on a virtual thread during I/O
            Thread.sleep(10);
            if (payload.isBlank()) {
                throw new IllegalArgumentException("Empty payload");
            }
            acceptedEvents.increment();
        } catch (IllegalArgumentException ex) {
            rejectedEvents.increment();
        } finally {
            downstreamPermits.release();
        }
    }

    /**
     * Fires 500 events at once on virtual threads with 32 permits; every 25th payload is blank.
     * Closing the executor waits for all tasks before the totals are printed. Accepted plus
     * rejected is 500, but the split changes from run to run because it depends on how many
     * events find a free permit.
     */
    public static void main(String[] args) throws Exception {
        var ingestor = new TelemetryIngestor(32);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 500; i++) {
                final int idx = i;
                executor.submit(() -> {
                    try {
                        ingestor.ingest(idx % 25 == 0 ? "" : "event-" + idx);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
        }
        System.out.println("Accepted: " + ingestor.acceptedEvents.sumThenReset());
        System.out.println("Rejected: " + ingestor.rejectedEvents.sumThenReset());
    }
}