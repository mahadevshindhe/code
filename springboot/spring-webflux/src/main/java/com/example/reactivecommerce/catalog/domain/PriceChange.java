package com.example.reactivecommerce.catalog.domain;

import java.time.Instant;
import java.util.UUID;

import com.example.reactivecommerce.shared.Money;

/** Domain event: a product's price changed. */
public record PriceChange(UUID productId, String sku, Money oldPrice, Money newPrice, Instant changedAt) {
}
