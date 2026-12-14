package com.examples.concurrency.lab08;

/** Lab 08: a blocking call against a scarce resource (think: a DB with a 10-connection pool). */
@FunctionalInterface
public interface InventoryClient {
    int stockFor(String sku) throws InterruptedException;
}
