package com.sysdesign.outbox;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * The polling publisher: reads unpublished outbox rows in id order, publishes each and marks it sent.
 * Publishing and marking are two steps, so a crash between them republishes the row on the next poll:
 * the outbox gives at-least-once delivery, and consumers must dedup by event_id.
 * (The alternative to polling is log tailing / CDC: Debezium reads the outbox inserts from the WAL.)
 */
public final class OutboxRelay {

    private final Database db;
    private final MessageBroker broker;
    /** Test hook: simulate the relay process dying after publishing, before the UPDATE. */
    private boolean crashBeforeMarking;

    public OutboxRelay(Database db, MessageBroker broker) {
        this.db = db;
        this.broker = broker;
    }

    public void setCrashBeforeMarking(boolean crash) {
        this.crashBeforeMarking = crash;
    }

    /** One polling cycle. Returns how many events were published and marked. */
    public int pollOnce(int batchSize) throws SQLException {
        int done = 0;
        try (Connection c = db.connect()) {
            // On PostgreSQL / MySQL 8 add FOR UPDATE SKIP LOCKED so several relay instances can share the work.
            List<MessageBroker.Event> batch = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("""
                    SELECT event_id, aggregate_id, event_type, payload FROM outbox
                    WHERE published_at IS NULL ORDER BY id FETCH FIRST ? ROWS ONLY""")) {
                ps.setInt(1, batchSize);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        batch.add(new MessageBroker.Event(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
                    }
                }
            }
            for (MessageBroker.Event e : batch) {
                try {
                    broker.publish(e); // keyed by aggregate id, so one order's events stay in order
                } catch (IllegalStateException brokerDown) {
                    return done; // stop at the first failure to keep order; rows stay unpublished for the next poll
                }
                if (crashBeforeMarking) {
                    crashBeforeMarking = false;
                    return done;
                }
                try (PreparedStatement mark = c.prepareStatement(
                        "UPDATE outbox SET published_at = CURRENT_TIMESTAMP WHERE event_id = ?")) {
                    mark.setString(1, e.eventId());
                    mark.executeUpdate();
                }
                done++;
            }
        }
        return done;
    }

    /** Housekeeping: the outbox is a buffer, not an archive. */
    public int deletePublished() throws SQLException {
        try (Connection c = db.connect()) {
            return c.createStatement().executeUpdate("DELETE FROM outbox WHERE published_at IS NOT NULL");
        }
    }
}
