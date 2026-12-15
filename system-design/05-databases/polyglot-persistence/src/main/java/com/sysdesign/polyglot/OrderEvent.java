package com.sysdesign.polyglot;

/**
 * A change to an order, as written to the outbox. {@code version} is the order's row version, so a
 * consumer can ignore duplicates and stale, out-of-order deliveries.
 */
public record OrderEvent(long eventId, long orderId, long version, String text, long amountCents, String day) {
}
