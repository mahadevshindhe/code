package com.sysdesign.outbox;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

/** Places orders and announces them, first the broken way (dual write) and then with an outbox. */
public final class OrderService {

    private final Database db;
    private final MessageBroker broker;

    public OrderService(Database db, MessageBroker broker) {
        this.db = db;
        this.broker = broker;
    }

    /**
     * Dual write: commit to the database, then publish. The two systems share no transaction, so a
     * failure between them leaves an order nobody hears about. (Publishing first has the mirror
     * problem: an event for an order that then fails to commit.)
     */
    public void placeOrderDualWrite(String orderId, String customer, String total) throws SQLException {
        try (Connection c = db.connect()) {
            insertOrder(c, orderId, customer, total);
        }
        broker.publish(new MessageBroker.Event(UUID.randomUUID().toString(), orderId, "OrderPlaced", payload(orderId, customer, total)));
    }

    /**
     * Outbox: the order row and the event row are written in one local ACID transaction. Either both
     * exist or neither does. A separate relay publishes the event later.
     */
    public void placeOrder(String orderId, String customer, String total) throws SQLException {
        try (Connection c = db.connect()) {
            c.setAutoCommit(false);
            try {
                insertOrder(c, orderId, customer, total);
                try (PreparedStatement ps = c.prepareStatement("""
                        INSERT INTO outbox (event_id, aggregate_type, aggregate_id, event_type, payload)
                        VALUES (?, 'Order', ?, 'OrderPlaced', ?)""")) {
                    ps.setString(1, UUID.randomUUID().toString());
                    ps.setString(2, orderId);
                    ps.setString(3, payload(orderId, customer, total));
                    ps.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }

    private static void insertOrder(Connection c, String orderId, String customer, String total) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO orders (id, customer, total) VALUES (?, ?, ?)")) {
            ps.setString(1, orderId);
            ps.setString(2, customer);
            ps.setBigDecimal(3, new java.math.BigDecimal(total));
            ps.executeUpdate();
        }
    }

    private static String payload(String orderId, String customer, String total) {
        // shortcut: hand-built JSON for three trusted fields; use Jackson for real payloads
        return "{\"orderId\":\"" + orderId + "\",\"customer\":\"" + customer + "\",\"total\":" + total + "}";
    }
}
