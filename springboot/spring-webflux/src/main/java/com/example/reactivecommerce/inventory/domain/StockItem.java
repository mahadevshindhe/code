package com.example.reactivecommerce.inventory.domain;

import java.time.Instant;
import java.util.UUID;

/** Stock of one product. {@code reserved <= onHand} is enforced here and by a database CHECK constraint. */
public record StockItem(UUID productId, int onHand, int reserved, long version, Instant updatedAt) {

    public StockItem {
        if (onHand < 0 || reserved < 0 || reserved > onHand) {
            throw new IllegalArgumentException("invalid stock: onHand=%d reserved=%d".formatted(onHand, reserved));
        }
    }

    public int available() {
        return onHand - reserved;
    }
}
