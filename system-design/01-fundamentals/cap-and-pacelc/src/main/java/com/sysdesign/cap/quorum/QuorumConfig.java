package com.sysdesign.cap.quorum;

/**
 * Dynamo-style tunable consistency: N replicas, a write waits for W acks, a read asks R replicas.
 * <p>
 * If W + R > N, every read set overlaps every write set, so a read sees the latest acknowledged write.
 * Lower W or R gives lower latency and higher availability, with stale reads possible.
 * Cassandra: QUORUM/QUORUM with RF=3 is W=2, R=2.
 */
public record QuorumConfig(int n, int w, int r) {

    public QuorumConfig {
        if (n < 1 || w < 1 || r < 1 || w > n || r > n) {
            throw new IllegalArgumentException("need 1 <= W, R <= N");
        }
    }

    public boolean readsSeeLatestWrite() { return w + r > n; }

    /** Writes still succeed with this many replicas down. */
    public int writeFailuresTolerated() { return n - w; }

    /** Reads still succeed with this many replicas down. */
    public int readFailuresTolerated() { return n - r; }

    /** Two concurrent writes can't both succeed on disjoint sets if W > N/2. */
    public boolean preventsSplitBrainWrites() { return 2 * w > n; }

    @Override
    public String toString() {
        return "N=%d W=%d R=%d".formatted(n, w, r);
    }
}
