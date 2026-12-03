package com.example.reactivecommerce.inventory.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.StockItemEntity;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Custom repository fragment. Spring Data merges it into {@link SpringDataStockItemRepository}
 * and routes these methods to {@link StockItemOperationsImpl} (the {@code Impl} suffix is the
 * convention). Use a fragment for queries that derived methods and {@code @Query} cannot
 * express well: arithmetic on columns, upserts, RETURNING.
 */
interface StockItemOperations {

    Mono<StockItemEntity> upsertAddOnHand(UUID productId, int quantity, Instant now);

    Mono<StockItemEntity> upsertSetOnHand(UUID productId, int onHand, Instant now);

    Mono<Long> reserveIfAvailable(UUID productId, int quantity, Instant now);

    Mono<Long> releaseReserved(UUID productId, int quantity, Instant now);

    Flux<StockItemEntity> findAvailableAtOrBelow(int threshold, int limit);
}
