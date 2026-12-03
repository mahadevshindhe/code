package com.example.reactivecommerce.catalog.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.example.reactivecommerce.platform.error.BusinessRuleException;
import com.example.reactivecommerce.shared.Money;

/** Product aggregate (immutable). {@code id} and {@code version} are null until persisted. */
public record Product(UUID id, String sku, String name, String description, String category, Money price,
                      boolean active, Long version, Instant createdAt, Instant updatedAt) {

    public Product {
        Objects.requireNonNull(sku, "sku");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static Product create(String sku, String name, String description, String category, Money price, Instant now) {
        return new Product(null, sku, name, description, category, price, true, null, now, now);
    }

    public Product changePrice(Money newPrice, Instant now) {
        if (!active) {
            throw new BusinessRuleException("The price of an inactive product cannot be changed");
        }
        return new Product(id, sku, name, description, category, newPrice, true, version, createdAt, now);
    }

    public Product deactivate(Instant now) {
        return active ? new Product(id, sku, name, description, category, price, false, version, createdAt, now) : this;
    }
}
