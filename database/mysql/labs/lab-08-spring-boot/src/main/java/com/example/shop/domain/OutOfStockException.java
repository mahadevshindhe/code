package com.example.shop.domain;

public class OutOfStockException extends RuntimeException {
    public OutOfStockException(String sku, int available, int requested) {
        super("Out of stock: " + sku + " available=" + available + " requested=" + requested);
    }
}
