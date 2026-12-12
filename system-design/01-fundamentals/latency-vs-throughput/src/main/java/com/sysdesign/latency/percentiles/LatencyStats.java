package com.sysdesign.latency.percentiles;

import java.util.Arrays;

/**
 * Summarizes a set of latency samples: mean, p50, p95, p99, p99.9, max.
 * <p>
 * Averages hide the tail: 99 requests at 10 ms and 1 at 2 s average to 30 ms,
 * yet 1 user in 100 waits 2 seconds. SLOs are written on percentiles for that reason.
 * In production use Micrometer timers with {@code publishPercentileHistogram()}
 * (or HdrHistogram) instead of keeping every sample.
 */
public record LatencyStats(int count, double mean, long p50, long p95, long p99, long p999, long max) {

    public static LatencyStats of(long[] samplesMillis) {
        if (samplesMillis.length == 0) throw new IllegalArgumentException("no samples");
        long[] sorted = samplesMillis.clone();
        Arrays.sort(sorted);
        return new LatencyStats(sorted.length,
                Arrays.stream(sorted).average().orElse(0),
                percentile(sorted, 50), percentile(sorted, 95), percentile(sorted, 99),
                percentile(sorted, 99.9), sorted[sorted.length - 1]);
    }

    /** Nearest-rank percentile: the smallest sample with at least p% of samples at or below it. */
    public static long percentile(long[] sorted, double p) {
        int rank = (int) Math.ceil(p / 100.0 * sorted.length);
        return sorted[Math.max(0, rank - 1)];
    }

    @Override
    public String toString() {
        return "n=%d mean=%.1f p50=%d p95=%d p99=%d p99.9=%d max=%d (ms)"
                .formatted(count, mean, p50, p95, p99, p999, max);
    }
}
