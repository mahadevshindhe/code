package com.example.orders.inventory;

public class InsufficientStockException extends RuntimeException {

    InsufficientStockException(String sku) {
        super("Not enough stock for product " + sku);
    }
}
