package com.sysdesign.latency.queueing;

/**
 * Formulas that link latency, throughput and concurrency.
 */
public final class QueueingMath {

    private QueueingMath() {}

    /**
     * Little's Law: L = λ × W. Items in the system = arrival rate × time each spends in it.
     * Used to size thread pools and connection pools.
     *
     * @return how many requests are in flight on average (= threads/connections needed)
     */
    public static double concurrencyNeeded(double requestsPerSecond, double latencySeconds) {
        return requestsPerSecond * latencySeconds;
    }

    /** Little's Law rearranged: the most throughput a fixed pool can deliver. λ = L / W. */
    public static double maxThroughput(int concurrency, double latencySeconds) {
        return concurrency / latencySeconds;
    }

    /**
     * Mean response time of a single-server queue (M/M/1): W = S / (1 − ρ).
     * At 50% utilization a request takes 2× its service time; at 90%, 10×; at 99%, 100×.
     * This is why you never run a service near 100% utilization.
     */
    public static double responseTime(double serviceTime, double utilization) {
        if (utilization < 0 || utilization >= 1) throw new IllegalArgumentException("utilization must be in [0, 1)");
        return serviceTime / (1 - utilization);
    }

    /**
     * Tail-latency amplification: a request that fans out to {@code n} backends is slow
     * if ANY one of them is slow. P(slow) = 1 − (1 − p)^n.
     * With 100 backends each slow 1% of the time, 63% of user requests are slow.
     */
    public static double probabilityAnySlow(double pSlowPerCall, int fanOut) {
        return 1 - Math.pow(1 - pSlowPerCall, fanOut);
    }
}
