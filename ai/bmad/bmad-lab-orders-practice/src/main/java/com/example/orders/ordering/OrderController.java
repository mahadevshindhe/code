package com.example.orders.ordering;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.orders.inventory.InsufficientStockException;
import com.example.orders.inventory.UnknownProductException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class OrderController {

    record PlaceOrder(@NotEmpty List<@NotNull @Valid Line> lines) {

        record Line(@NotNull @Pattern(regexp = "[A-Z0-9-]{1,50}") String sku, @Min(1) int quantity) {
        }
    }

    record OrderView(UUID id, OrderState state, List<OrderLine> lines, BigDecimal total) {

        static OrderView of(Order order) {
            return new OrderView(order.id(), order.state(), order.lines(), order.total());
        }
    }

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    OrderView place(@Valid @RequestBody PlaceOrder request, Principal customer) {
        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (var line : request.lines()) {
            if (quantities.put(line.sku(), line.quantity()) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product " + line.sku() + " is repeated");
            }
        }
        return OrderView.of(orders.place(customer.getName(), quantities));
    }

    /** Another customer's order gets the same answer as an unknown one, so nobody learns that it exists. */
    @GetMapping("/orders/{id}")
    OrderView view(@PathVariable UUID id, Principal customer) {
        return orders.find(id, customer.getName())
                .map(OrderView::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    @ExceptionHandler
    ProblemDetail unknownProduct(UnknownProductException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail insufficientStock(InsufficientStockException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }
}
