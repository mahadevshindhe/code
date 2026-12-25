package com.example.gateway.order;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import io.micrometer.context.ContextExecutorService;
import io.micrometer.context.ContextSnapshotFactory;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/orders")
public class OrderController {

    public record Order(String id, String customerId, String status, String amount, String currency) {
    }

    public record CreateOrder(
            @NotBlank String customerId,
            @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,2})?") String amount,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    private final Map<String, Order> orders = new ConcurrentHashMap<>(Map.of(
            "1001", new Order("1001", "c-1", "CONFIRMED", "42.50", "GBP")));
    private final AtomicInteger lastId = new AtomicInteger(1001);
    private final RestClient inventory;
    private final RestClient payments;
    private final boolean parallel;

    /** Carries trace and correlation ID to its threads; a plain executor would lose both. */
    private final ExecutorService executor = ContextExecutorService.wrap(
            Executors.newVirtualThreadPerTaskExecutor(), ContextSnapshotFactory.builder().build());

    public OrderController(RestClient inventoryClient, RestClient paymentClient,
            @Value("${lab.parallel-calls}") boolean parallel) {
        this.inventory = inventoryClient;
        this.payments = paymentClient;
        this.parallel = parallel;
    }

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
        // Stock and shipping do not depend on each other, so nothing forces a sequence.
        if (parallel) {
            CompletableFuture.allOf(
                    CompletableFuture.runAsync(this::checkStock, executor),
                    CompletableFuture.runAsync(this::estimateShipping, executor)).join();
        } else {
            checkStock();
            estimateShipping();
        }
        String id = String.valueOf(lastId.incrementAndGet());
        payments.post().uri("/payments")
                .body(Map.of("orderId", id, "amount", request.amount(), "currency", request.currency()))
                .retrieve().toBodilessEntity();

        Order order = new Order(id, request.customerId(), "CONFIRMED", request.amount(), request.currency());
        orders.put(id, order);
        log.info("Order {} created", id);
        return ResponseEntity.created(URI.create("/api/v1/orders/" + id)).body(order);
    }

    private void checkStock() {
        inventory.get().uri("/stock").retrieve().toBodilessEntity();
    }

    private void estimateShipping() {
        inventory.get().uri("/shipping-estimate").retrieve().toBodilessEntity();
    }

    @ExceptionHandler({RestClientException.class, CompletionException.class})
    ProblemDetail dependencyFailed(Exception failure) {
        log.warn("Dependency failed", failure);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "A service needed for this order failed.");
    }

    @PreDestroy
    void shutdown() {
        executor.close();
    }
}
