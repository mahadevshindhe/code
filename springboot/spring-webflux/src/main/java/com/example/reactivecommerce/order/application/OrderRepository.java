package com.example.reactivecommerce.order.application;

import java.time.Instant;
import java.util.UUID;

import com.example.reactivecommerce.order.domain.Order;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface OrderRepository {

    /** Fails with ConflictException if the customer already used this idempotency key. */
    Mono<Order> insert(Order order);

    Mono<Order> findById(UUID id);

    Mono<Order> findByIdempotencyKey(UUID customerId, String idempotencyKey);

    /** Optimistic: fails if the order changed since it was read. */
    Mono<Order> update(Order order);

    /** Keyset pagination: orders strictly older than (createdAt, id), newest first. Both null: first page. */
    Flux<Order> findForCustomer(UUID customerId, Instant beforeCreatedAt, UUID beforeId, int limit);
}
