package com.example.orders.ordering;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.example.orders.inventory.Inventory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderService {

    private final Inventory inventory;
    private final OrderRepository orders;
    private final OrderHistoryRepository history;
    private final Clock clock;

    OrderService(Inventory inventory, OrderRepository orders, OrderHistoryRepository history, Clock clock) {
        this.inventory = inventory;
        this.orders = orders;
        this.history = history;
        this.clock = clock;
    }

    /** Stock, order and history are saved together or not at all (AD-2). */
    @Transactional
    Order place(String customerId, Map<String, Integer> quantities) {
        UUID id = UUID.randomUUID();
        var prices = inventory.reserve(id, quantities);
        List<OrderLine> lines = quantities.entrySet().stream()
                .map(line -> new OrderLine(line.getKey(), line.getValue(), prices.get(line.getKey())))
                .toList();
        Order order = new Order(id, customerId, lines);
        orders.save(order);
        history.save(new OrderHistory(order, "Stock reserved", clock.instant()));
        return order;
    }

    Optional<Order> find(UUID id, String customerId) {
        return orders.findByIdAndCustomerId(id, customerId);
    }
}
