package com.sysdesign.outbox;

import java.sql.SQLException;

/** Runs every transactional-outbox scenario in order. */
public class OutboxDemo {

    public static void main(String[] args) throws SQLException {
        dualWrite();
        atomicOutbox();
        brokerOutage();
        relayCrashAndIdempotentConsumer();
    }

    static void dualWrite() throws SQLException {
        header("1. Dual write: the order commits, then the broker is down");
        Database db = new Database("dual");
        MessageBroker broker = new MessageBroker();
        OrderService svc = new OrderService(db, broker);
        broker.setAvailable(false);
        try {
            svc.placeOrderDualWrite("o-1", "ann", "42.00");
        } catch (IllegalStateException e) {
            System.out.println("publish failed: " + e.getMessage());
        }
        System.out.println("orders in DB: " + db.count("SELECT COUNT(*) FROM orders")
                + ", events published: " + broker.published().size() + " -> shipping never hears about o-1");
    }

    static void atomicOutbox() throws SQLException {
        header("2. Outbox: order row and event row commit or roll back together");
        Database db = new Database("atomic");
        OrderService svc = new OrderService(db, new MessageBroker());
        svc.placeOrder("o-1", "ann", "42.00");
        try {
            svc.placeOrder("o-1", "bob", "10.00"); // duplicate primary key: the transaction fails
        } catch (SQLException e) {
            System.out.println("second insert failed: " + e.getClass().getSimpleName());
        }
        System.out.println("orders: " + db.count("SELECT COUNT(*) FROM orders")
                + ", outbox rows: " + db.count("SELECT COUNT(*) FROM outbox") + " -> no event without its order, no order without its event");
    }

    static void brokerOutage() throws SQLException {
        header("3. Broker outage: orders keep being accepted, events wait in the outbox");
        Database db = new Database("outage");
        MessageBroker broker = new MessageBroker();
        OrderService svc = new OrderService(db, broker);
        OutboxRelay relay = new OutboxRelay(db, broker);
        broker.setAvailable(false);
        for (int i = 1; i <= 3; i++) {
            svc.placeOrder("o-" + i, "c" + i, "10.00");
        }
        System.out.println("relay during outage published " + relay.pollOnce(100)
                + ", pending: " + db.count("SELECT COUNT(*) FROM outbox WHERE published_at IS NULL"));
        broker.setAvailable(true);
        System.out.println("broker back, relay published " + relay.pollOnce(100) + " in order: "
                + broker.published().stream().map(MessageBroker.Event::key).toList());
        System.out.println("cleanup deleted " + relay.deletePublished() + " published rows");
    }

    static void relayCrashAndIdempotentConsumer() throws SQLException {
        header("4. Relay crashes after publishing, before marking: duplicate, absorbed by the consumer");
        Database db = new Database("crash");
        MessageBroker broker = new MessageBroker();
        new OrderService(db, broker).placeOrder("o-9", "eve", "99.00");
        OutboxRelay relay = new OutboxRelay(db, broker);
        relay.setCrashBeforeMarking(true);
        relay.pollOnce(100);
        relay.pollOnce(100); // restarted relay publishes the same row again
        System.out.println("broker received " + broker.published().size() + " copies of event " + broker.published().get(0).eventId());

        ShippingConsumer shipping = new ShippingConsumer(db);
        for (MessageBroker.Event e : broker.published()) {
            System.out.println("shipping.handle -> " + (shipping.handle(e) ? "applied" : "duplicate, skipped"));
        }
        System.out.println("shipments created: " + db.count("SELECT COUNT(*) FROM shipments"));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
