package com.example.gateway.order;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/orders")
public class OrderController {

    /** Amounts are strings in JSON, because floating-point numbers lose precision. */
    public record Money(String amount, String currency) {
    }

    public record Order(String id, String customerId, String status, Money total) {
    }

    public record CreateOrder(
            @NotBlank String customerId,
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String amount,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    private static final long MAX_DELAY_MS = 10_000;

    private final Map<String, Order> orders = new ConcurrentHashMap<>(Map.of(
            "1001", new Order("1001", "c-1", "CONFIRMED", new Money("42.50", "GBP"))));
    private final AtomicInteger lastId = new AtomicInteger(1001);

    /** delayMs exists for failure scenario F2 of the lab. */
    @GetMapping("/{id}")
    Order find(@PathVariable String id, @RequestParam(defaultValue = "0") long delayMs) throws InterruptedException {
        Thread.sleep(Math.clamp(delayMs, 0, MAX_DELAY_MS));
        Order order = orders.get(id);
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
        }
        return order;
    }

    @PostMapping
    ResponseEntity<Order> create(@Valid @RequestBody CreateOrder request) {
        String id = String.valueOf(lastId.incrementAndGet());
        Order order = new Order(id, request.customerId(), "CONFIRMED", new Money(request.amount(), request.currency()));
        orders.put(id, order);
        return ResponseEntity.created(URI.create("/orders/" + id)).body(order);
    }

    @GetMapping(path = "/export", produces = "text/csv")
    String export() {
        StringBuilder csv = new StringBuilder("id,customerId,status,amount,currency\n");
        orders.values().forEach(order -> csv.append(String.join(",", order.id(), order.customerId(), order.status(),
                order.total().amount(), order.total().currency())).append('\n'));
        return csv.toString();
    }
}
