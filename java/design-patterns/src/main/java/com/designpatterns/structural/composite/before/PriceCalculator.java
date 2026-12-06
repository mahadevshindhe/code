package com.designpatterns.structural.composite.before;

import java.util.ArrayList;
import java.util.List;

/**
 * BEFORE: the calculator must know every kind of element and walk the tree
 * itself with instanceof checks. A new kind of container or item breaks it,
 * and the {@code List<Object>} accepts anything.
 */
public class PriceCalculator {

    public int total(Object item) {
        if (item instanceof Product p) {
            return p.price;
        }
        if (item instanceof Box b) {
            int sum = 0;
            for (Object child : b.contents) {
                sum += total(child);
            }
            return sum;
        }
        throw new IllegalArgumentException("Unknown item: " + item);
    }
}

class Product {
    final String name;
    final int price;

    Product(String name, int price) {
        this.name = name;
        this.price = price;
    }
}

class Box {
    final List<Object> contents = new ArrayList<>();

    Box add(Object item) {
        contents.add(item);
        return this;
    }
}
