package com.example.gateway.orderv2;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** One model and one store for both API versions. */
@Component
public class OrderStore {

    public record Customer(String givenName, String familyName) {
    }

    public record Money(String amount, String currency) {
    }

    public record Line(String sku, int quantity) {
    }

    public record Order(String id, Customer customer, Money total, List<Line> lines) {
    }

    private final Map<String, Order> orders = new ConcurrentHashMap<>(Map.of("1001",
            new Order("1001", new Customer("Asha", "Rao"), new Money("42.50", "GBP"), List.of())));
    private final AtomicInteger lastId = new AtomicInteger(1001);

    Order find(String id) {
        Order order = orders.get(id);
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
        }
        return order;
    }

    Order create(Customer customer, Money total, List<Line> lines) {
        String id = String.valueOf(lastId.incrementAndGet());
        Order order = new Order(id, customer, total, lines);
        orders.put(id, order);
        return order;
    }
}
