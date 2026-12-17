package com.sysdesign.eda;

import com.sysdesign.eda.BankAccount.Deposited;
import com.sysdesign.eda.BankAccount.Opened;
import com.sysdesign.eda.BankAccount.Withdrawn;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Runs every event-driven architecture scenario in order. */
public class EdaDemo {

    // Domain events for the choreography scenario: past tense, facts that already happened.
    public record OrderPlaced(String orderId, String sku, int qty) {
    }

    public record StockReserved(String orderId) {
    }

    public record StockRejected(String orderId, String reason) {
    }

    public record OrderConfirmed(String orderId) {
    }

    public record OrderCancelled(String orderId, String reason) {
    }

    public record CustomerAddressChanged(String customerId, String address) {
    }

    public static void main(String[] args) {
        choreography();
        eventCarriedStateTransfer();
        eventSourcing();
        optimisticConcurrency();
        projectionRebuild();
    }

    /** Order and Inventory react to each other's events; no service calls another, nobody orchestrates. */
    public static EventBus choreography() {
        header("1. Choreography: services react to events, no central coordinator");
        EventBus bus = new EventBus();
        Map<String, Integer> stock = new HashMap<>(Map.of("book", 5, "lamp", 0));
        Map<String, String> orderStatus = new HashMap<>();

        bus.subscribe("inventory", OrderPlaced.class, e -> {
            int have = stock.get(e.sku());
            if (have >= e.qty()) {
                stock.put(e.sku(), have - e.qty());
                bus.publish(new StockReserved(e.orderId()));
            } else {
                bus.publish(new StockRejected(e.orderId(), e.sku() + " out of stock"));
            }
        });
        bus.subscribe("orders", StockReserved.class, e -> {
            orderStatus.put(e.orderId(), "CONFIRMED");
            bus.publish(new OrderConfirmed(e.orderId()));
        });
        bus.subscribe("orders", StockRejected.class, e -> {
            orderStatus.put(e.orderId(), "CANCELLED");
            bus.publish(new OrderCancelled(e.orderId(), e.reason()));
        });
        bus.subscribe("email", OrderConfirmed.class, e -> {
            throw new IllegalStateException("SMTP timeout");
        });

        orderStatus.put("o-1", "PENDING");
        bus.publish(new OrderPlaced("o-1", "book", 2));
        orderStatus.put("o-2", "PENDING");
        bus.publish(new OrderPlaced("o-2", "lamp", 1));

        bus.published().forEach(e -> System.out.println("  " + e));
        System.out.println("order status: " + orderStatus + ", stock: " + stock);
        System.out.println("failed handlers (isolated, retry later): " + bus.failures());
        return bus;
    }

    static void eventCarriedStateTransfer() {
        header("2. Event-carried state transfer: Shipping keeps its own copy of customer addresses");
        EventBus bus = new EventBus();
        Map<String, String> shippingAddressCopy = new HashMap<>();
        bus.subscribe("shipping", CustomerAddressChanged.class, e -> shippingAddressCopy.put(e.customerId(), e.address()));
        bus.publish(new CustomerAddressChanged("c-9", "1 Main St"));
        bus.publish(new CustomerAddressChanged("c-9", "22 Oak Ave"));
        System.out.println("Shipping reads its local copy, even with Customer service down: " + shippingAddressCopy.get("c-9"));
        System.out.println("(vs event notification: the event says only 'c-9 changed' and Shipping calls Customer back)");
    }

    static void eventSourcing() {
        header("3. Event sourcing: the stream is the source of truth, state is a fold over it");
        EventStore store = new EventStore();
        store.append("acc-1", 0, List.of(new Opened("acc-1", "Ann"), new Deposited("acc-1", 10_000)));
        BankAccount acc = BankAccount.replay(store.load("acc-1"));
        store.append("acc-1", acc.version(), acc.withdraw(2_500));
        store.load("acc-1").forEach(e -> System.out.println("  " + e));
        System.out.println("balance rebuilt from events: " + BankAccount.replay(store.load("acc-1")).balance() + " cents");
        try {
            BankAccount now = BankAccount.replay(store.load("acc-1"));
            now.withdraw(1_000_000);
        } catch (IllegalStateException e) {
            System.out.println("command rejected, no event written: " + e.getMessage());
        }
    }

    static void optimisticConcurrency() {
        header("4. Two requests withdraw from the same account at once: expected-version check");
        EventStore store = new EventStore();
        store.append("acc-2", 0, List.of(new Opened("acc-2", "Bob"), new Deposited("acc-2", 5_000)));
        BankAccount seenByA = BankAccount.replay(store.load("acc-2"));
        BankAccount seenByB = BankAccount.replay(store.load("acc-2"));
        store.append("acc-2", seenByA.version(), seenByA.withdraw(4_000));
        System.out.println("A withdrew 4000 at version " + seenByA.version());
        try {
            store.append("acc-2", seenByB.version(), seenByB.withdraw(4_000));
        } catch (EventStore.ConcurrencyException e) {
            System.out.println("B rejected: " + e.getMessage() + " -> reload and retry the command");
            BankAccount reloaded = BankAccount.replay(store.load("acc-2"));
            try {
                reloaded.withdraw(4_000);
            } catch (IllegalStateException again) {
                System.out.println("B retried on fresh state: " + again.getMessage());
            }
        }
    }

    static void projectionRebuild() {
        header("5. Projections (CQRS read models) are disposable: rebuild by replaying the log");
        EventStore store = new EventStore();
        Map<String, Long> totals = new HashMap<>();
        store.subscribe(se -> {
            if (se.event() instanceof Deposited d) {
                totals.merge("deposited", d.cents(), Long::sum);
            } else if (se.event() instanceof Withdrawn w) {
                totals.merge("withdrawn", w.cents(), Long::sum);
            }
        });
        store.append("a", 0, List.of(new Opened("a", "x"), new Deposited("a", 100)));
        store.append("b", 0, List.of(new Opened("b", "y"), new Deposited("b", 300), new Withdrawn("b", 50)));
        System.out.println("live projection: " + totals);

        // New read model added later: count accounts per owner initial. Catch up from position 0.
        Map<Character, Integer> byInitial = new HashMap<>();
        store.readAll(0).stream()
                .filter(se -> se.event() instanceof Opened)
                .forEach(se -> byInitial.merge(((Opened) se.event()).owner().charAt(0), 1, Integer::sum));
        System.out.println("new projection built from history: " + byInitial);
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
