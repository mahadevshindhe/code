package com.sysdesign.cap.pacelc;

import java.time.Duration;
import java.util.List;

/**
 * The "ELC" half of PACELC: even with no partition, waiting for more replicas costs latency.
 * <p>
 * A write that needs {@code acks} acknowledgements finishes when the acks-th fastest replica answers.
 * With replicas in other regions, strong consistency (wait for all or a cross-region quorum)
 * costs a cross-region round trip on every write.
 */
public final class ReplicationLatencyModel {

    private ReplicationLatencyModel() {}

    public static Duration writeLatency(List<Duration> replicaRoundTrips, int acks) {
        if (acks < 1 || acks > replicaRoundTrips.size()) {
            throw new IllegalArgumentException("acks must be between 1 and " + replicaRoundTrips.size());
        }
        return replicaRoundTrips.stream().sorted().toList().get(acks - 1);
    }
}
