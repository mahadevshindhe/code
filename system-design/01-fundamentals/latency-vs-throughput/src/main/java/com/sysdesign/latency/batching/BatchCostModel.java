package com.sysdesign.latency.batching;

/**
 * The classic trade-off: batching raises throughput and also raises latency.
 * <p>
 * Each call to a backend pays a fixed overhead (network round trip, fsync, transaction commit)
 * plus a small per-item cost. Sending items in batches spreads the overhead over many items,
 * but an item has to wait for its batch to fill (or for a linger timeout).
 * <p>
 * Real knobs: Kafka producer {@code batch.size} / {@code linger.ms},
 * JDBC {@code hibernate.jdbc.batch_size}, {@code addBatch()/executeBatch()}.
 */
public record BatchCostModel(double overheadPerCallMs, double costPerItemMs) {

    /** Time to send one batch. */
    public double callTimeMs(int batchSize) {
        return overheadPerCallMs + costPerItemMs * batchSize;
    }

    /** Items per second for one sender. */
    public double throughputPerSec(int batchSize) {
        return batchSize * 1000.0 / callTimeMs(batchSize);
    }

    /**
     * Average latency of one item when items arrive at {@code arrivalsPerSec}:
     * on average it waits for half of the batch to fill, then for the call itself.
     */
    public double avgItemLatencyMs(int batchSize, double arrivalsPerSec) {
        double fillTimeMs = (batchSize - 1) * 1000.0 / arrivalsPerSec;
        return fillTimeMs / 2 + callTimeMs(batchSize);
    }
}
