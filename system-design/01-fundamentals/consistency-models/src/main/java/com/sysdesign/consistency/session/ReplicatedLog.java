package com.sysdesign.consistency.session;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A leader with an append-only log and replicas that apply it with a lag.
 * Each replica knows how far it has applied ({@code appliedIndex}), like a PostgreSQL LSN or MySQL GTID.
 */
public class ReplicatedLog {

    public record Entry(String key, String value) {}

    /** A value read from some node, with the log position that node had reached. */
    public record Read(Optional<String> value, long position, String servedBy) {}

    private final List<Entry> log = new ArrayList<>();
    private final long[] appliedIndex;
    private final List<Map<String, String>> replicaData = new ArrayList<>();

    public ReplicatedLog(int replicas) {
        appliedIndex = new long[replicas];
        for (int i = 0; i < replicas; i++) replicaData.add(new HashMap<>());
    }

    /** @return the log position of this write */
    public synchronized long write(String key, String value) {
        log.add(new Entry(key, value));
        return log.size();
    }

    public synchronized Read readLeader(String key) {
        String v = null;
        for (Entry e : log) if (e.key().equals(key)) v = e.value();
        return new Read(Optional.ofNullable(v), log.size(), "leader");
    }

    public synchronized Read readReplica(int replica, String key) {
        return new Read(Optional.ofNullable(replicaData.get(replica).get(key)), appliedIndex[replica], "replica-" + replica);
    }

    /** Replica applies the log up to {@code position} (replication catching up). */
    public synchronized void replicateTo(int replica, long position) {
        long target = Math.min(position, log.size());
        for (long i = appliedIndex[replica]; i < target; i++) {
            Entry e = log.get((int) i);
            replicaData.get(replica).put(e.key(), e.value());
        }
        appliedIndex[replica] = Math.max(appliedIndex[replica], target);
    }

    public synchronized long appliedIndex(int replica) { return appliedIndex[replica]; }

    public int replicaCount() { return appliedIndex.length; }
}
