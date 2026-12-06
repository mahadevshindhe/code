package com.designpatterns.structural.composite.after;

import java.util.ArrayList;
import java.util.List;

/**
 * AFTER: leaves and containers share one interface. The client calls
 * {@link #price()} on anything; boxes delegate to their children recursively.
 */
public interface OrderItem {
    int price();
}

/** Leaf. */
record Product(String name, int price) implements OrderItem { }

/** Composite. */
class Box implements OrderItem {

    private final List<OrderItem> contents = new ArrayList<>();

    Box add(OrderItem item) {
        contents.add(item);
        return this;
    }

    @Override
    public int price() {
        return contents.stream().mapToInt(OrderItem::price).sum();
    }
}
