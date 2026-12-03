package com.example.reactivecommerce.inventory.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/** Persistence records of the inventory context (package-private: never leave the adapter). */
final class InventoryEntities {

    private InventoryEntities() {
    }

    @Table("inventory_items")
    record StockItemEntity(@Id UUID productId, int onHand, int reserved, @Version Long version, Instant updatedAt) {
    }

    @Table("inventory_reservations")
    record ReservationEntity(@Id UUID id, UUID orderId, String status, @Version Long version,
                             Instant createdAt, Instant updatedAt) {

        ReservationEntity withId(UUID newId) {
            return new ReservationEntity(newId, orderId, status, version, createdAt, updatedAt);
        }

        ReservationEntity withVersion(Long newVersion) {
            return new ReservationEntity(id, orderId, status, newVersion, createdAt, updatedAt);
        }
    }

    /** Composite primary key (reservation_id, product_id): no {@code @Id}, written via R2dbcEntityTemplate. */
    @Table("inventory_reservation_lines")
    record ReservationLineEntity(UUID reservationId, UUID productId, int quantity) {
    }
}
