package com.sysdesign.outbox;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OutboxTest {

    private final Database db = new Database("t" + UUID.randomUUID());
    private final MessageBroker broker = new MessageBroker();
    private final OrderService orders = new OrderService(db, broker);
    private final OutboxRelay relay = new OutboxRelay(db, broker);

    @Test
    void dualWriteLosesTheEventWhenTheBrokerIsDown() throws SQLException {
        broker.setAvailable(false);
        assertThrows(IllegalStateException.class, () -> orders.placeOrderDualWrite("o", "c", "1.00"));
        assertEquals(1, db.count("SELECT COUNT(*) FROM orders"));
        assertTrue(broker.published().isEmpty());
    }

    @Test
    void orderAndOutboxRowAreAtomic() throws SQLException {
        orders.placeOrder("o", "c", "1.00");
        assertThrows(SQLException.class, () -> orders.placeOrder("o", "c", "2.00"));
        assertEquals(1, db.count("SELECT COUNT(*) FROM orders"));
        assertEquals(1, db.count("SELECT COUNT(*) FROM outbox"));
    }

    @Test
    void relayPublishesInOrderAndRetriesAfterAnOutage() throws SQLException {
        broker.setAvailable(false);
        orders.placeOrder("o1", "c", "1.00");
        orders.placeOrder("o2", "c", "1.00");
        assertEquals(0, relay.pollOnce(10));
        broker.setAvailable(true);
        assertEquals(2, relay.pollOnce(10));
        assertEquals(List.of("o1", "o2"), broker.published().stream().map(MessageBroker.Event::key).toList());
        assertEquals(0, relay.pollOnce(10), "nothing left");
        assertEquals(2, relay.deletePublished());
    }

    @Test
    void batchSizeLimitsOnePoll() throws SQLException {
        for (int i = 0; i < 5; i++) {
            orders.placeOrder("o" + i, "c", "1.00");
        }
        assertEquals(2, relay.pollOnce(2));
        assertEquals(3, relay.pollOnce(10));
    }

    @Test
    void relayCrashCausesADuplicateThatTheConsumerSkips() throws SQLException {
        orders.placeOrder("o", "c", "1.00");
        relay.setCrashBeforeMarking(true);
        assertEquals(0, relay.pollOnce(10));
        assertEquals(1, relay.pollOnce(10));
        assertEquals(2, broker.published().size());
        assertEquals(broker.published().get(0).eventId(), broker.published().get(1).eventId());

        ShippingConsumer shipping = new ShippingConsumer(db);
        assertTrue(shipping.handle(broker.published().get(0)));
        assertFalse(shipping.handle(broker.published().get(1)));
        assertEquals(1, db.count("SELECT COUNT(*) FROM shipments"));
    }
}
