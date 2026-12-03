package com.example.reactivecommerce.inventory.domain;

import java.util.UUID;

import com.example.reactivecommerce.platform.error.BusinessRuleException;

/** A context-specific exception extending the non-sealed BusinessRuleException (HTTP 422). */
public class InsufficientStockException extends BusinessRuleException {

    private final UUID productId;

    public InsufficientStockException(UUID productId, int requested) {
        super("Insufficient stock for product %s: requested %d".formatted(productId, requested));
        this.productId = productId;
    }

    public UUID productId() {
        return productId;
    }
}
