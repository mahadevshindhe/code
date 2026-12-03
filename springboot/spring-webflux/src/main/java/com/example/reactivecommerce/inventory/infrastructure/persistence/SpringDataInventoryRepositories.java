package com.example.reactivecommerce.inventory.infrastructure.persistence;

import java.util.UUID;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.ReservationEntity;
import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.StockItemEntity;

import reactor.core.publisher.Mono;

/** Derived CRUD plus the custom SQL fragment, as one repository. */
interface SpringDataStockItemRepository extends ReactiveCrudRepository<StockItemEntity, UUID>, StockItemOperations {
}

interface SpringDataReservationRepository extends ReactiveCrudRepository<ReservationEntity, UUID> {

    Mono<ReservationEntity> findByOrderId(UUID orderId);
}
