package com.sysdesign.sqlnosql;

import java.time.LocalDate;
import java.util.List;

/** The shared domain: the same orders are stored three ways. */
public final class Model {

    private Model() {
    }

    public record Customer(long id, String name) {
    }

    public record Product(long id, String name, long priceCents) {
    }

    public record Order(long id, long customerId, LocalDate date) {
    }

    public record OrderLine(long orderId, long productId, int qty) {
    }

    /** One order with its lines, as the application sees it before it is stored. */
    public record PlacedOrder(Order order, List<OrderLine> lines) {
    }
}
