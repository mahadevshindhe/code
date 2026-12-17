package com.sysdesign.eda;

import com.sysdesign.eda.BankAccount.Deposited;
import com.sysdesign.eda.BankAccount.Opened;
import com.sysdesign.eda.EdaDemo.OrderCancelled;
import com.sysdesign.eda.EdaDemo.OrderConfirmed;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EdaTest {

    @Test
    void choreographyConfirmsInStockOrdersAndCancelsTheRest() {
        EventBus bus = EdaDemo.choreography();
        assertTrue(bus.published().contains(new OrderConfirmed("o-1")));
        assertTrue(bus.published().stream().anyMatch(e -> e instanceof OrderCancelled c && c.orderId().equals("o-2")));
        assertEquals(1, bus.failures().size(), "the failing email handler is recorded, not propagated");
    }

    @Test
    void busDeliversByTypeAndIsolatesFailures() {
        EventBus bus = new EventBus();
        List<String> seen = new ArrayList<>();
        bus.subscribe("bad", String.class, s -> {
            throw new RuntimeException("boom");
        });
        bus.subscribe("good", String.class, seen::add);
        bus.subscribe("ints", Integer.class, i -> seen.add("int"));
        bus.publish("hello");
        assertEquals(List.of("hello"), seen);
        assertEquals("boom", bus.failures().get("bad <- String"));
    }

    @Test
    void aggregateStateIsRebuiltFromEvents() {
        EventStore store = new EventStore();
        store.append("a", 0, List.of(new Opened("a", "Ann"), new Deposited("a", 100)));
        BankAccount acc = BankAccount.replay(store.load("a"));
        store.append("a", acc.version(), acc.withdraw(30));
        BankAccount again = BankAccount.replay(store.load("a"));
        assertEquals(70, again.balance());
        assertEquals(3, again.version());
        assertThrows(IllegalStateException.class, () -> again.withdraw(71));
        assertThrows(IllegalArgumentException.class, () -> again.deposit(0));
    }

    @Test
    void staleExpectedVersionIsRejected() {
        EventStore store = new EventStore();
        store.append("a", 0, List.of(new Opened("a", "Ann")));
        store.append("a", 1, List.of(new Deposited("a", 1)));
        assertThrows(EventStore.ConcurrencyException.class, () -> store.append("a", 1, List.of(new Deposited("a", 1))));
        assertEquals(2, store.load("a").size());
    }

    @Test
    void readAllGivesGlobalOrderForCatchUp() {
        EventStore store = new EventStore();
        store.append("a", 0, List.of(new Opened("a", "x")));
        store.append("b", 0, List.of(new Opened("b", "y")));
        store.append("a", 1, List.of(new Deposited("a", 5)));
        var after1 = store.readAll(1);
        assertEquals(List.of(2L, 3L), after1.stream().map(EventStore.StoredEvent::position).toList());
        assertEquals("b", after1.get(0).streamId());
    }
}
