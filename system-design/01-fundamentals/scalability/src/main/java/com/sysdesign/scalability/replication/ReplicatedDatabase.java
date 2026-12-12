package com.sysdesign.scalability.replication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A primary database and N read replicas with asynchronous replication.
 * <p>
 * Writes go to the primary and sit in a replication log until {@link #replicate()} runs,
 * which is how replication lag appears in real systems (MySQL, PostgreSQL streaming replication).
 */
public class ReplicatedDatabase {

    private final Map<String, String> primary = new HashMap<>();
    private final List<Map<String, String>> replicas = new ArrayList<>();
    private final List<Map.Entry<String, String>> pendingLog = new ArrayList<>();

    public ReplicatedDatabase(int replicaCount) {
        for (int i = 0; i < replicaCount; i++) replicas.add(new HashMap<>());
    }

    public synchronized void writeToPrimary(String key, String value) {
        primary.put(key, value);
        pendingLog.add(Map.entry(key, value));
    }

    public synchronized Optional<String> readFromPrimary(String key) {
        return Optional.ofNullable(primary.get(key));
    }

    public synchronized Optional<String> readFromReplica(int replica, String key) {
        return Optional.ofNullable(replicas.get(replica).get(key));
    }

    /** Ships the replication log to every replica: lag ends here. */
    public synchronized void replicate() {
        for (var entry : pendingLog) {
            for (var r : replicas) r.put(entry.getKey(), entry.getValue());
        }
        pendingLog.clear();
    }

    public int replicaCount() { return replicas.size(); }
}
