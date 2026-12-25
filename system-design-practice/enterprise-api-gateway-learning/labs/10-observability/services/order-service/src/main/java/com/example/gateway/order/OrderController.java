package com.example.gateway.order;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class OrderController {

    public record Order(String id, String status) {
    }

    private final Map<String, Order> orders = Map.of("1001", new Order("1001", "CONFIRMED"));
    private final FaultInjector faults;

    public OrderController(FaultInjector faults) {
        this.faults = faults;
    }

    @GetMapping("/orders/{id}")
    Order find(@PathVariable String id) {
        faults.apply();
        Order order = orders.get(id);
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
        }
        return order;
    }
}
