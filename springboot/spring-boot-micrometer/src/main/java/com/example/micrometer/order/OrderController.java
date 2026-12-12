package com.example.micrometer.order;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * No metric code here: Spring MVC already records http.server.requests for every endpoint,
 * tagged with uri TEMPLATE (/orders/{id}, not /orders/123), method, status, outcome, exception.
 */
@RestController
@RequestMapping("/orders")
class OrderController {

    private final OrderService orderService;

    OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Order place(@Valid @RequestBody PlaceOrderRequest request) {
        return orderService.place(request);
    }

    @GetMapping("/{id}")
    Order find(@PathVariable String id) {
        return orderService.find(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    @GetMapping
    List<Order> recent(@RequestParam(defaultValue = "20") int limit) {
        return orderService.recent(Math.clamp(limit, 1, 100));
    }

    @DeleteMapping("/{id}")
    Order cancel(@PathVariable String id) {
        return orderService.cancel(id);
    }

    @PostMapping("/report")
    String report() {
        return orderService.generateReport();
    }
}
