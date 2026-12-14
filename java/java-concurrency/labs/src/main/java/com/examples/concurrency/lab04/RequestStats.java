package com.examples.concurrency.lab04;

import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;

/**
 * Lab 04: hot-path metrics. LongAdder stripes the count across cells, so writers rarely collide;
 * the price is that sum() is not an atomic snapshot. Perfect for metrics, wrong for IDs.
 */
public final class RequestStats {

    private final LongAdder requests = new LongAdder();
    private final LongAdder totalLatencyMicros = new LongAdder();
    private final LongAccumulator maxLatencyMicros = new LongAccumulator(Math::max, 0);

    public void record(long latencyMicros) {
        requests.increment();
        totalLatencyMicros.add(latencyMicros);
        maxLatencyMicros.accumulate(latencyMicros);
    }

    public long count() {
        return requests.sum();
    }

    public long max() {
        return maxLatencyMicros.get();
    }

    public double mean() {
        long n = requests.sum();
        return n == 0 ? 0 : (double) totalLatencyMicros.sum() / n;
    }
}
