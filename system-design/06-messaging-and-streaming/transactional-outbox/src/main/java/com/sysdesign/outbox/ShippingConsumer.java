package com.sysdesign.outbox;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;

/**
 * The idempotent receiver (inbox pattern): the event id is inserted into processed_events in the same
 * transaction as the side effect. A redelivered event hits the primary key and is skipped, so
 * at-least-once delivery produces exactly-once effects.
 */
public final class ShippingConsumer {

    private final Database db;

    public ShippingConsumer(Database db) {
        this.db = db;
    }

    /** Returns true if the event was applied, false if it was a duplicate. */
    public boolean handle(MessageBroker.Event e) throws SQLException {
        try (Connection c = db.connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement seen = c.prepareStatement("INSERT INTO processed_events (event_id) VALUES (?)");
                 PreparedStatement ship = c.prepareStatement("INSERT INTO shipments (order_id) VALUES (?)")) {
                seen.setString(1, e.eventId());
                seen.executeUpdate();
                ship.setString(1, e.key());
                ship.executeUpdate();
                c.commit();
                return true;
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                c.rollback();
                return false;
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }
}
