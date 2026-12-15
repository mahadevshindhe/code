package com.sysdesign.replication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Leaderless replication (Dynamo, Cassandra, Riak): every replica accepts writes. A write needs W
 * acks and a read asks R replicas; if W + R > N every read set overlaps every write set, so the read
 * sees the latest acknowledged write. Versions here come from one counter standing in for the
 * coordinator's timestamp.
 */
public final class QuorumStore {

    public record Versioned(String value, long version) {
    }

    public static final class QuorumNotMetException extends RuntimeException {
        QuorumNotMetException(String msg) {
            super(msg);
        }
    }

    private final int n;
    private final int w;
    private final int r;
    private final List<Map<String, Versioned>> replicas = new ArrayList<>();
    private long clock;

    public long readRepairs;

    public QuorumStore(int n, int w, int r) {
        if (w > n || r > n || w < 1 || r < 1) {
            throw new IllegalArgumentException("need 1 <= W, R <= N");
        }
        this.n = n;
        this.w = w;
        this.r = r;
        for (int i = 0; i < n; i++) {
            replicas.add(new HashMap<>());
        }
    }

    public boolean overlaps() {
        return w + r > n;
    }

    /** The write reaches only the replicas in {@code reachable} (the rest are partitioned away or slow). */
    public void write(String key, String value, Set<Integer> reachable) {
        if (reachable.size() < w) {
            throw new QuorumNotMetException("write reached " + reachable.size() + " replicas, W=" + w);
        }
        Versioned v = new Versioned(value, ++clock);
        reachable.forEach(i -> replicas.get(i).put(key, v));
    }

    /** Reads the replicas in {@code contacted}, returns the newest version and repairs stale ones. */
    public String read(String key, Set<Integer> contacted) {
        if (contacted.size() < r) {
            throw new QuorumNotMetException("read reached " + contacted.size() + " replicas, R=" + r);
        }
        Versioned newest = null;
        for (int i : contacted) {
            Versioned v = replicas.get(i).get(key);
            if (v != null && (newest == null || v.version() > newest.version())) {
                newest = v;
            }
        }
        if (newest == null) {
            return null;
        }
        for (int i : contacted) {
            Versioned v = replicas.get(i).get(key);
            if (v == null || v.version() < newest.version()) {
                replicas.get(i).put(key, newest);
                readRepairs++;
            }
        }
        return newest.value();
    }

    /** Anti-entropy (Cassandra "nodetool repair", Merkle-tree sync): converge every replica. */
    public void antiEntropy() {
        Map<String, Versioned> newest = new HashMap<>();
        for (Map<String, Versioned> rep : replicas) {
            rep.forEach((k, v) -> newest.merge(k, v, (a, b) -> a.version() >= b.version() ? a : b));
        }
        replicas.forEach(rep -> rep.putAll(newest));
    }

    public String rawValue(int replica, String key) {
        Versioned v = replicas.get(replica).get(key);
        return v == null ? null : v.value();
    }
}
