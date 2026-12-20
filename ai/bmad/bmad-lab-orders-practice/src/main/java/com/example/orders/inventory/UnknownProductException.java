package com.example.orders.inventory;

public class UnknownProductException extends RuntimeException {

    UnknownProductException(String sku) {
        super("Unknown product " + sku);
    }
}
