package com.examples.codesmells.dispensables.dataclass.before;

/** All of Order's behavior lives here instead of in Order. */
public class OrderService {

    public double total(Order order) {
        double sum = 0;
        for (double price : order.getLinePrices()) {
            sum += price;
        }
        return sum;
    }

    public void addLine(Order order, double price) {
        if (!"OPEN".equals(order.getStatus())) {
            throw new IllegalStateException("Order is not open");
        }
        order.getLinePrices().add(price);
    }

    public void submit(Order order) {
        if (order.getLinePrices().isEmpty()) {
            throw new IllegalStateException("Empty order");
        }
        order.setStatus("SUBMITTED");
    }
}
