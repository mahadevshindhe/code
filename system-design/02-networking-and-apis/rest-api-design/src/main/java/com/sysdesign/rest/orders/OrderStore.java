package com.sysdesign.rest.orders;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

/** In-memory stand-in for the orders table. Every change bumps {@code version}, which becomes the ETag. */
public final class OrderStore {

    public enum Status { PLACED, SHIPPED, CANCELLED }

    public record Order(long id, String customer, String item, int quantity, Status status, int version) {

        public Map<String, Object> toJson() {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("id", id);
            json.put("customer", customer);
            json.put("item", item);
            json.put("quantity", quantity);
            json.put("status", status.name());
            return json;
        }

        public String etag() {
            return "\"v" + version + '"';
        }
    }

    public static final class VersionConflictException extends RuntimeException {
        public VersionConflictException(long id, int expected, int actual) {
            super("order " + id + " is at version " + actual + ", not " + expected);
        }
    }

    private final ConcurrentSkipListMap<Long, Order> orders = new ConcurrentSkipListMap<>();
    private final AtomicLong ids = new AtomicLong();

    public Order create(String customer, String item, int quantity) {
        Order order = new Order(ids.incrementAndGet(), customer, item, quantity, Status.PLACED, 1);
        orders.put(order.id(), order);
        return order;
    }

    public Optional<Order> find(long id) {
        return Optional.ofNullable(orders.get(id));
    }

    /** Applies the change only if the caller saw the current version (compare-and-set). */
    public Order update(long id, int expectedVersion, UnaryOperator<Order> change) {
        Order[] result = new Order[1];
        orders.computeIfPresent(id, (key, current) -> {
            if (current.version() != expectedVersion) {
                throw new VersionConflictException(id, expectedVersion, current.version());
            }
            Order changed = change.apply(current);
            result[0] = new Order(id, changed.customer(), changed.item(), changed.quantity(), changed.status(), current.version() + 1);
            return result[0];
        });
        if (result[0] == null) {
            throw new IllegalArgumentException("order " + id + " not found");
        }
        return result[0];
    }

    /** Keyset page: orders with id greater than {@code afterId}, oldest first. */
    public List<Order> page(long afterId, int limit, Status statusFilter) {
        return orders.tailMap(afterId, false).values().stream()
                .filter(o -> statusFilter == null || o.status() == statusFilter)
                .limit(limit)
                .toList();
    }
}
