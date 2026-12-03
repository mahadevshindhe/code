package com.example.reactivecommerce.catalog.application;

import java.util.UUID;

import com.example.reactivecommerce.catalog.domain.Product;

import reactor.core.publisher.Mono;

/** Read-through cache port. Implementations may fail; the service treats every failure as a cache miss. */
public interface ProductCache {

    Mono<Product> get(UUID id);

    Mono<Void> put(Product product);

    Mono<Void> evict(UUID id);
}
