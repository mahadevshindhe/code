package com.example.gateway.orderv1;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Contract: contracts/orders-v1.yaml. Maintenance only. */
@RestController
@RequestMapping("/orders")
public class OrderController {

    public record Order(String id, String customerName, String total) {
    }

    public record CreateOrder(
            @NotBlank String customerName,
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String total) {
    }

    private final Map<String, Order> orders = new ConcurrentHashMap<>(Map.of(
            "1001", new Order("1001", "Asha Rao", "42.50")));
    private final AtomicInteger lastId = new AtomicInteger(1001);

    @GetMapping("/{id}")
    Order find(@PathVariable String id) {
        Order order = orders.get(id);
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
        }
        return order;
    }

    @PostMapping
    ResponseEntity<Order> create(@Valid @RequestBody CreateOrder request) {
        String id = String.valueOf(lastId.incrementAndGet());
        Order order = new Order(id, request.customerName(), request.total());
        orders.put(id, order);
        return ResponseEntity.created(URI.create("/api/v1/orders/" + id)).body(order);
    }
}
