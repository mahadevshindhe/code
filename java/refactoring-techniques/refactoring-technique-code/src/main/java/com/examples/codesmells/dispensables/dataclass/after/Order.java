package com.examples.codesmells.dispensables.dataclass.after;

import java.util.ArrayList;
import java.util.List;

/**
 * Fix: Encapsulate Collection, Remove Setting Method, then Move Method. The behavior from
 * OrderService moves into Order, so Order now protects its own rules. OrderService is no longer needed.
 */
public class Order {
    public enum Status { OPEN, SUBMITTED }

    private final List<Double> linePrices = new ArrayList<>();
    private Status status = Status.OPEN;

    public void addLine(double price) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("Order is not open");
        }
        linePrices.add(price);
    }

    public void submit() {
        if (linePrices.isEmpty()) {
            throw new IllegalStateException("Empty order");
        }
        status = Status.SUBMITTED;
    }

    public double total() {
        return linePrices.stream().mapToDouble(Double::doubleValue).sum();
    }

    public List<Double> linePrices() {
        return List.copyOf(linePrices);
    }

    public Status status() {
        return status;
    }
}
