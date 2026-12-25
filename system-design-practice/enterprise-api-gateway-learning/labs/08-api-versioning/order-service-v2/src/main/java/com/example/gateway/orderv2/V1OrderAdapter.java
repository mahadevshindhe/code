package com.example.gateway.orderv2;

import java.net.URI;
import java.util.List;

import com.example.gateway.orderv2.OrderStore.Customer;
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

/** Exercise 5: serves the v1 contract from the v2 model, so that order-service-v1 can be switched off. */
@RestController
@RequestMapping("/v1/orders")
public class V1OrderAdapter {

    /** v1 has no currency field. It was documented as pounds sterling. */
    private static final String V1_CURRENCY = "GBP";

    public record V1Order(String id, String customerName, String total) {
    }

    public record V1CreateOrder(
            @NotBlank String customerName,
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String total) {
    }

    private final OrderStore orders;

    public V1OrderAdapter(OrderStore orders) {
        this.orders = orders;
    }

    @GetMapping("/{id}")
    V1Order find(@PathVariable String id) {
        return toV1(orders.find(id));
    }

    @PostMapping
    ResponseEntity<V1Order> create(@Valid @RequestBody V1CreateOrder request) {
        V1Order order = toV1(orders.create(splitName(request.customerName()),
                new Money(request.total(), V1_CURRENCY), List.of()));
        return ResponseEntity.created(URI.create("/api/v1/orders/" + order.id())).body(order);
    }

    private static V1Order toV1(Order order) {
        Customer customer = order.customer();
        return new V1Order(order.id(), (customer.givenName() + " " + customer.familyName()).strip(), order.total().amount());
    }

    /** The last word becomes the family name. Joining both parts again always restores the v1 value. */
    private static Customer splitName(String name) {
        String trimmed = name.strip();
        int space = trimmed.lastIndexOf(' ');
        return space < 0 ? new Customer(trimmed, "")
                : new Customer(trimmed.substring(0, space), trimmed.substring(space + 1));
    }
}
