package com.example.gateway.order;

import java.math.BigDecimal;
import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class OrderController {

    public record Money(
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String value,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    public record Order(String id, String status, Money total) {
    }

    /** Old contract: the total is a string in GBP. */
    public record OrderV1(String id, String status, String total) {
    }

    public record CreateOrder(@NotNull @Valid Money total) {
    }

    private record Row(String id, String status, BigDecimal amount, String currency) {

        Order toOrder() {
            return new Order(id, status, new Money(amount.toPlainString(), currency));
        }
    }

    private final JdbcClient jdbc;

    public OrderController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/v2/orders/{id}")
    Order find(@PathVariable String id, @AuthenticationPrincipal Jwt token) {
        // The owner is part of the query, so another customer's order looks like a missing one.
        return jdbc.sql("""
                        select id, status, amount, currency from customer_order
                        where id = :id and subject = :subject""")
                .param("id", id).param("subject", token.getSubject())
                .query(Row.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."))
                .toOrder();
    }

    /** Adapter for v1 clients, as in Lab 08. */
    @GetMapping("/v1/orders/{id}")
    OrderV1 findV1(@PathVariable String id, @AuthenticationPrincipal Jwt token) {
        Order order = find(id, token);
        return new OrderV1(order.id(), order.status(), order.total().value());
    }

    @PostMapping("/v2/orders")
    ResponseEntity<Order> create(@Valid @RequestBody CreateOrder request, @AuthenticationPrincipal Jwt token) {
        BigDecimal amount = new BigDecimal(request.total().value());
        if (amount.signum() == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The total must be greater than zero.");
        }
        Order order = jdbc.sql("""
                        insert into customer_order (subject, status, amount, currency)
                        values (:subject, 'CONFIRMED', :amount, :currency)
                        returning id, status, amount, currency""")
                .param("subject", token.getSubject())
                .param("amount", amount)
                .param("currency", request.total().currency())
                .query(Row.class).single().toOrder();
        return ResponseEntity.created(URI.create("/api/v2/orders/" + order.id())).body(order);
    }
}
