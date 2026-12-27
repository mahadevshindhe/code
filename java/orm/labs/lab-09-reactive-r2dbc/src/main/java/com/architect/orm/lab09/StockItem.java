package com.architect.orm.lab09;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/** An immutable row: there is no persistence context, so nothing tracks changes to it. */
public record StockItem(@Id Long id, String sku, int quantity, @Version Long version) {

    /** A null id and version mark the item as new. */
    public static StockItem create(String sku, int quantity) {
        return new StockItem(null, sku, quantity, null);
    }

    public StockItem take(int amount) {
        if (amount > quantity) {
            throw new IllegalStateException("Only " + quantity + " left of " + sku);
        }
        return new StockItem(id, sku, quantity - amount, version);
    }
}
