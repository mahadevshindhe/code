package com.sysdesign.tx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Multi-version concurrency control, the way PostgreSQL, Oracle, InnoDB and most modern engines do
 * it: a write adds a new version stamped with the commit timestamp; a reader picks the newest
 * version visible at its read timestamp, so readers never block writers. The isolation level only
 * changes which timestamp a read uses and what is checked at commit.
 * Single-threaded on purpose: tests interleave transactions step by step.
 */
public final class MvccStore {

    public enum Isolation {
        /** Each statement sees the latest committed data. No commit-time checks: lost updates and write skew pass. */
        READ_COMMITTED,
        /** One snapshot for the whole transaction; first committer wins on write-write conflicts (PostgreSQL REPEATABLE READ). */
        SNAPSHOT,
        /** Snapshot plus validation that nothing it read changed before commit (optimistic, in the spirit of PostgreSQL SSI). */
        SERIALIZABLE
    }

    public static final class SerializationFailure extends RuntimeException {
        SerializationFailure(String msg) {
            super(msg);
        }
    }

    private record Version(long commitTs, String value) {
    }

    private final Map<String, List<Version>> versions = new HashMap<>();
    private long clock;

    public Tx begin(Isolation isolation) {
        return new Tx(isolation, clock);
    }

    /** Autocommit write, for setting up data. */
    public void put(String key, String value) {
        Tx tx = begin(Isolation.READ_COMMITTED);
        tx.put(key, value);
        tx.commit();
    }

    public String latest(String key) {
        return visible(key, clock);
    }

    /** Old versions no transaction can see any more are garbage: PostgreSQL VACUUM, InnoDB purge. */
    public int versionCount(String key) {
        return versions.getOrDefault(key, List.of()).size();
    }

    private String visible(String key, long ts) {
        List<Version> vs = versions.getOrDefault(key, List.of());
        for (int i = vs.size() - 1; i >= 0; i--) {
            if (vs.get(i).commitTs() <= ts) {
                return vs.get(i).value();
            }
        }
        return null;
    }

    private long lastCommitTs(String key) {
        List<Version> vs = versions.getOrDefault(key, List.of());
        return vs.isEmpty() ? 0 : vs.get(vs.size() - 1).commitTs();
    }

    public final class Tx {
        private final Isolation isolation;
        private final long startTs;
        private final Map<String, String> writes = new LinkedHashMap<>();
        private final Set<String> reads = new HashSet<>();
        private boolean finished;

        private Tx(Isolation isolation, long startTs) {
            this.isolation = isolation;
            this.startTs = startTs;
        }

        public String get(String key) {
            check();
            if (writes.containsKey(key)) {
                return writes.get(key); // a transaction sees its own writes
            }
            reads.add(key);
            return visible(key, isolation == Isolation.READ_COMMITTED ? clock : startTs);
        }

        public void put(String key, String value) {
            check();
            writes.put(key, value);
        }

        public void commit() {
            check();
            finished = true;
            if (isolation != Isolation.READ_COMMITTED) {
                for (String key : writes.keySet()) {
                    if (lastCommitTs(key) > startTs) {
                        throw new SerializationFailure("write-write conflict on " + key + ": another transaction committed it first");
                    }
                }
            }
            if (isolation == Isolation.SERIALIZABLE && !writes.isEmpty()) { // read-only: serializable at its snapshot
                for (String key : reads) {
                    if (lastCommitTs(key) > startTs) {
                        throw new SerializationFailure("read of " + key + " is stale: committing would not be serializable");
                    }
                }
            }
            long commitTs = ++clock;
            writes.forEach((k, v) -> versions.computeIfAbsent(k, x -> new ArrayList<>()).add(new Version(commitTs, v)));
        }

        public void rollback() {
            finished = true;
        }

        private void check() {
            if (finished) {
                throw new IllegalStateException("transaction already finished");
            }
        }
    }
}
