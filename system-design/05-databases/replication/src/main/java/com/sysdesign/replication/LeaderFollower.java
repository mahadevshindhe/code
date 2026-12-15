package com.sysdesign.replication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Single-leader replication (PostgreSQL streaming replication, MySQL binlog replication, MongoDB
 * replica sets). The leader appends every write to its log (WAL/binlog) with a log sequence number
 * (LSN); followers apply the log in order. The replication mode decides when the client gets its ack.
 */
public final class LeaderFollower {

    public enum Mode {
        /** Ack after the leader's local write. Fast; a leader crash loses whatever followers hadn't received. */
        ASYNC,
        /** Ack after one follower has the entry too (MySQL semi-sync, PostgreSQL synchronous_standby_names with ANY 1). */
        SEMI_SYNC,
        /** Ack after every follower has it. No loss, but one slow or dead follower blocks all writes. */
        SYNC
    }

    public record Entry(long lsn, String key, String value) {
    }

    public static final class Node {
        final String name;
        final Map<String, String> data = new HashMap<>();
        long appliedLsn;
        boolean up = true;

        Node(String name) {
            this.name = name;
        }

        void apply(Entry e) {
            data.put(e.key(), e.value());
            appliedLsn = e.lsn();
        }

        public long appliedLsn() {
            return appliedLsn;
        }

        public String name() {
            return name;
        }
    }

    public static final class WriteUnavailableException extends RuntimeException {
        WriteUnavailableException(String msg) {
            super(msg);
        }
    }

    private final Mode mode;
    private Node leader;
    private final List<Node> followers = new ArrayList<>();
    private final List<Entry> log = new ArrayList<>();
    private long nextLsn = 1;

    public long leaderFallbackReads;

    public LeaderFollower(Mode mode, int followerCount) {
        this.mode = mode;
        leader = new Node("leader");
        for (int i = 0; i < followerCount; i++) {
            followers.add(new Node("follower-" + i));
        }
    }

    /** Returns the LSN the client can use as a read-your-writes token. */
    public long write(String key, String value) {
        if (mode == Mode.SYNC && followers.stream().anyMatch(f -> !f.up)) {
            throw new WriteUnavailableException("SYNC: a follower is down, the write cannot be acknowledged");
        }
        if (mode == Mode.SEMI_SYNC && followers.stream().noneMatch(f -> f.up)) {
            throw new WriteUnavailableException("SEMI_SYNC: no follower available to acknowledge");
        }
        Entry e = new Entry(nextLsn++, key, value);
        log.add(e);
        leader.apply(e);
        switch (mode) {
            case SYNC -> followers.forEach(this::catchUp);
            case SEMI_SYNC -> catchUp(followers.stream().filter(f -> f.up).findFirst().orElseThrow());
            case ASYNC -> {
            }
        }
        return e.lsn();
    }

    /** Ship up to {@code maxEntries} pending log entries to one follower: lag is a per-follower thing. */
    public void replicate(int follower, int maxEntries) {
        Node f = followers.get(follower);
        if (!f.up) {
            return;
        }
        for (Entry e : log) {
            if (maxEntries == 0) {
                return;
            }
            if (e.lsn() > f.appliedLsn) {
                f.apply(e);
                maxEntries--;
            }
        }
    }

    private void catchUp(Node f) {
        for (Entry e : log) {
            if (e.lsn() > f.appliedLsn) {
                f.apply(e);
            }
        }
    }

    public void replicateAll() {
        for (int i = 0; i < followers.size(); i++) {
            replicate(i, Integer.MAX_VALUE);
        }
    }

    public String readLeader(String key) {
        return leader.data.get(key);
    }

    /** Plain follower read: possibly stale. */
    public String readFollower(int follower, String key) {
        return followers.get(follower).data.get(key);
    }

    /**
     * Read-your-writes: the client remembers the LSN of its last write; a follower that hasn't applied
     * it yet is skipped and the read goes to the leader (or the client waits).
     */
    public String readYourWrites(int follower, String key, long minLsn) {
        Node f = followers.get(follower);
        if (f.up && f.appliedLsn >= minLsn) {
            return f.data.get(key);
        }
        leaderFallbackReads++;
        return leader.data.get(key);
    }

    /** Leader lag in log entries, what {@code pg_stat_replication.replay_lsn} tracks. */
    public long lag(int follower) {
        return leader.appliedLsn - followers.get(follower).appliedLsn;
    }

    /**
     * The leader dies. The most up-to-date live follower is promoted; writes it never received are
     * gone even though clients were told they succeeded. Returns how many acknowledged writes were lost.
     */
    public long failover() {
        leader.up = false;
        Node best = followers.stream().filter(f -> f.up)
                .max((a, b) -> Long.compare(a.appliedLsn, b.appliedLsn))
                .orElseThrow(() -> new IllegalStateException("no follower to promote"));
        long lost = leader.appliedLsn - best.appliedLsn;
        followers.remove(best);
        log.removeIf(e -> e.lsn() > best.appliedLsn); // the old leader's tail is discarded
        leader = best;
        nextLsn = best.appliedLsn + 1;
        for (Node f : followers) { // followers ahead of the new leader would diverge; real systems rewind them (pg_rewind)
            if (f.appliedLsn > best.appliedLsn) {
                f.data.clear();
                f.data.putAll(best.data);
                f.appliedLsn = best.appliedLsn;
            }
        }
        return lost;
    }

    public void setUp(int follower, boolean up) {
        followers.get(follower).up = up;
    }

    public Node leader() {
        return leader;
    }

    public int followerCount() {
        return followers.size();
    }
}
