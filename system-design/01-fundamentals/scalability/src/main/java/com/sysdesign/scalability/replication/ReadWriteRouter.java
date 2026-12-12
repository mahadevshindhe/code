package com.sysdesign.scalability.replication;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Scales reads by sending them to replicas and writes to the primary.
 * <p>
 * Spring equivalent: {@code AbstractRoutingDataSource} keyed on
 * {@code @Transactional(readOnly = true)}.
 * <p>
 * Replication lag breaks "read your own writes": a user updates their profile,
 * the next read hits a stale replica, and the update seems lost.
 * With {@code stickyWindow} set, a user who wrote recently reads from the primary.
 */
public class ReadWriteRouter {

    private final ReplicatedDatabase db;
    private final Duration stickyWindow;
    private final Clock clock;
    private final Map<String, Instant> lastWriteByUser = new ConcurrentHashMap<>();
    private final AtomicInteger nextReplica = new AtomicInteger();

    /** @param stickyWindow {@link Duration#ZERO} disables read-your-writes */
    public ReadWriteRouter(ReplicatedDatabase db, Duration stickyWindow, Clock clock) {
        this.db = db;
        this.stickyWindow = stickyWindow;
        this.clock = clock;
    }

    public void write(String userId, String key, String value) {
        db.writeToPrimary(key, value);
        lastWriteByUser.put(userId, clock.instant());
    }

    public Optional<String> read(String userId, String key) {
        Instant lastWrite = lastWriteByUser.get(userId);
        boolean recentlyWrote = lastWrite != null
                && clock.instant().isBefore(lastWrite.plus(stickyWindow));
        if (recentlyWrote || db.replicaCount() == 0) return db.readFromPrimary(key);
        int replica = Math.floorMod(nextReplica.getAndIncrement(), db.replicaCount());
        return db.readFromReplica(replica, key);
    }
}
