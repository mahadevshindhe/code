package com.example.gateway.orderv2;

import java.net.URI;
import java.util.List;

import com.example.gateway.orderv2.OrderStore.Customer;
import com.example.gateway.orderv2.OrderStore.Line;
import com.example.gateway.orderv2.OrderStore.Money;
import com.example.gateway.orderv2.OrderStore.Order;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Contract: contracts/orders-v2.yaml. */
@RestController
@RequestMapping("/orders")
public class OrderController {

    public record CustomerInput(@NotBlank String givenName, @NotBlank String familyName) {
    }

    public record MoneyInput(
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String amount,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    public record CreateOrder(@NotNull @Valid CustomerInput customer, @NotNull @Valid MoneyInput total, List<Line> lines) {
    }

    private final OrderStore orders;

    public OrderController(OrderStore orders) {
        this.orders = orders;
    }

    @GetMapping("/{id}")
    Order find(@PathVariable String id) {
        return orders.find(id);
    }

    @PostMapping
    ResponseEntity<Order> create(@Valid @RequestBody CreateOrder request) {
        Order order = orders.create(
                new Customer(request.customer().givenName(), request.customer().familyName()),
                new Money(request.total().amount(), request.total().currency()),
                request.lines() == null ? List.of() : request.lines());
        return ResponseEntity.created(URI.create("/api/v2/orders/" + order.id())).body(order);
    }
}
