package com.example.reactivecommerce.inventory.application;

import java.time.Instant;
import java.util.UUID;

import com.example.reactivecommerce.inventory.domain.Reservation;
import com.example.reactivecommerce.inventory.domain.StockItem;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Outbound port for inventory. Stock changes are expressed as atomic single-statement operations
 * ({@code tryReserve}, {@code addOnHand}), not read-modify-write. The database checks and updates
 * in one step, so concurrent requests cannot oversell, and no locks are held between round trips.
 */
public interface InventoryRepository {

    Mono<StockItem> findStock(UUID productId);

    /** Upsert: creates the stock row on first restock. Fails with ResourceNotFoundException for an unknown product. */
    Mono<StockItem> addOnHand(UUID productId, int quantity, Instant now);

    /** Upsert with absolute value (warehouse sync). Fails with BusinessRuleException if below the reserved quantity. */
    Mono<StockItem> setOnHand(UUID productId, int onHand, Instant now);

    /** Atomically reserves {@code quantity} if available. @return false when there is not enough stock */
    Mono<Boolean> tryReserve(UUID productId, int quantity, Instant now);

    Mono<Void> releaseReserved(UUID productId, int quantity, Instant now);

    /** Inserts the reservation and its lines. Fails with ConflictException if the order already has one. */
    Mono<Reservation> insertReservation(Reservation reservation);

    Mono<Reservation> findReservationByOrder(UUID orderId);

    /** Optimistic status update of the reservation root. */
    Mono<Reservation> updateReservationStatus(Reservation reservation);

    /** Products whose available quantity is at or below {@code threshold}, lowest first. */
    Flux<StockItem> findLowStock(int threshold, int limit);
}
