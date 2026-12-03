package com.example.reactivecommerce.catalog.application;

import java.util.UUID;

import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.shared.paging.PageQuery;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Outbound port for products. {@link #save} has the same contract as the customer port: a stale
 * version fails with OptimisticLockingFailureException, a duplicate SKU with ConflictException.
 */
public interface ProductRepository {

    Mono<Product> findById(UUID id);

    Mono<Product> save(Product product);

    /** Active products only. @param category {@code null} for all categories */
    Flux<Product> findActivePage(String category, PageQuery query);

    /** @param category {@code null} for all categories */
    Mono<Long> countActive(String category);
}
