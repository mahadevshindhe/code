package com.example.reactivecommerce.inventory.infrastructure.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Repository;

import com.example.reactivecommerce.inventory.application.InventoryRepository;
import com.example.reactivecommerce.inventory.domain.Reservation;
import com.example.reactivecommerce.inventory.domain.Reservation.ReservationStatus;
import com.example.reactivecommerce.inventory.domain.StockItem;
import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.ReservationEntity;
import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.ReservationLineEntity;
import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.StockItemEntity;
import com.example.reactivecommerce.platform.error.BusinessRuleException;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.platform.persistence.SqlStates;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adapter for the inventory port. It combines three R2DBC tools, each where it fits best:
 * the derived repository for CRUD, the custom fragment (DatabaseClient SQL) for atomic
 * arithmetic updates, and {@link R2dbcEntityTemplate} for the composite-key line table and
 * criteria-based updates.
 */
@Repository
class R2dbcInventoryRepository implements InventoryRepository {

    private final SpringDataStockItemRepository stock;
    private final SpringDataReservationRepository reservations;
    private final R2dbcEntityTemplate template;

    R2dbcInventoryRepository(SpringDataStockItemRepository stock, SpringDataReservationRepository reservations,
                             R2dbcEntityTemplate template) {
        this.stock = stock;
        this.reservations = reservations;
        this.template = template;
    }

    @Override
    public Mono<StockItem> findStock(UUID productId) {
        return stock.findById(productId).map(R2dbcInventoryRepository::toDomain);
    }

    @Override
    public Mono<StockItem> addOnHand(UUID productId, int quantity, Instant now) {
        return stock.upsertAddOnHand(productId, quantity, now)
                .map(R2dbcInventoryRepository::toDomain)
                .onErrorMap(DataAccessException.class, e -> translate(e, productId));
    }

    @Override
    public Mono<StockItem> setOnHand(UUID productId, int onHand, Instant now) {
        return stock.upsertSetOnHand(productId, onHand, now)
                .map(R2dbcInventoryRepository::toDomain)
                .onErrorMap(DataAccessException.class, e -> translate(e, productId));
    }

    @Override
    public Mono<Boolean> tryReserve(UUID productId, int quantity, Instant now) {
        return stock.reserveIfAvailable(productId, quantity, now).map(updated -> updated == 1);
    }

    @Override
    public Mono<Void> releaseReserved(UUID productId, int quantity, Instant now) {
        return stock.releaseReserved(productId, quantity, now)
                .flatMap(updated -> updated == 1 ? Mono.<Void>empty()
                        : Mono.error(new IllegalStateException("cannot release %d of product %s".formatted(quantity, productId))));
    }

    @Override
    public Mono<Reservation> insertReservation(Reservation r) {
        ReservationEntity root = new ReservationEntity(null, r.orderId(), r.status().name(), null, r.createdAt(), r.updatedAt());
        return reservations.save(root)
                .flatMap(saved -> Flux.fromIterable(r.lines())
                        .concatMap(line -> template.insert(new ReservationLineEntity(saved.id(), line.productId(), line.quantity())))
                        .then(Mono.just(toDomain(saved, r))))
                .onErrorMap(DataAccessException.class, e -> SqlStates.is(e, SqlStates.UNIQUE_VIOLATION)
                        ? new ConflictException("Order %s already has a reservation".formatted(r.orderId()), e)
                        : e);
    }

    @Override
    public Mono<Reservation> findReservationByOrder(UUID orderId) {
        // Two queries assemble the 1:N aggregate (root, then lines). With a join, the root
        // columns would repeat on every line row.
        return reservations.findByOrderId(orderId)
                .flatMap(root -> template.select(ReservationLineEntity.class)
                        .matching(query(where("reservationId").is(root.id())).sort(org.springframework.data.domain.Sort.by("productId")))
                        .all()
                        .map(l -> new Reservation.Line(l.productId(), l.quantity()))
                        .collectList()
                        .map(lines -> new Reservation(root.id(), root.orderId(), ReservationStatus.valueOf(root.status()), lines,
                                root.version(), root.createdAt(), root.updatedAt())));
    }

    @Override
    public Mono<Reservation> updateReservationStatus(Reservation r) {
        ReservationEntity entity = new ReservationEntity(r.id(), r.orderId(), r.status().name(), r.version(), r.createdAt(), r.updatedAt());
        return reservations.save(entity).map(saved -> toDomain(saved, r)); // @Version guards concurrent status changes
    }

    @Override
    public Flux<StockItem> findLowStock(int threshold, int limit) {
        return stock.findAvailableAtOrBelow(threshold, limit).map(R2dbcInventoryRepository::toDomain);
    }

    private static Throwable translate(DataAccessException e, UUID productId) {
        if (SqlStates.is(e, SqlStates.FOREIGN_KEY_VIOLATION)) {
            return new ResourceNotFoundException("Product", productId);
        }
        if (SqlStates.is(e, SqlStates.CHECK_VIOLATION)) {
            return new BusinessRuleException("On-hand quantity for product %s cannot be below the reserved quantity".formatted(productId));
        }
        return e;
    }

    private static StockItem toDomain(StockItemEntity e) {
        return new StockItem(e.productId(), e.onHand(), e.reserved(), e.version(), e.updatedAt());
    }

    private static Reservation toDomain(ReservationEntity saved, Reservation source) {
        return new Reservation(saved.id(), saved.orderId(), ReservationStatus.valueOf(saved.status()), source.lines(),
                saved.version(), saved.createdAt(), saved.updatedAt());
    }
}
