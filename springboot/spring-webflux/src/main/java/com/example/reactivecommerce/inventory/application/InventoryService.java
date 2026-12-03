package com.example.reactivecommerce.inventory.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.example.reactivecommerce.catalog.application.ProductService;
import com.example.reactivecommerce.inventory.domain.InsufficientStockException;
import com.example.reactivecommerce.inventory.domain.Reservation;
import com.example.reactivecommerce.inventory.domain.Reservation.ReservationStatus;
import com.example.reactivecommerce.inventory.domain.StockItem;
import com.example.reactivecommerce.platform.error.BusinessRuleException;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.platform.web.RequestParams;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Inventory use cases, showing both styles of reactive transaction:
 * <ul>
 *   <li>{@link #reserve}: <b>programmatic</b> with {@link TransactionalOperator}. The boundary
 *       is an operator in the pipeline, so the retry-after-conflict step can run
 *       <i>outside</i> the rolled-back transaction.</li>
 *   <li>{@link #release}: <b>declarative</b> with {@code @Transactional}. Spring sees the
 *       {@code Mono} return type and uses the ReactiveTransactionManager.</li>
 * </ul>
 * Either way the transaction lives in the Reactor Context, not in a ThreadLocal. It follows the
 * pipeline across threads and spans exactly the subscription it wraps. One R2DBC connection
 * is pinned to it until commit or rollback.
 */
@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final InventoryRepository inventory;
    private final WarehouseGateway warehouse;
    private final ProductService products;
    private final TransactionalOperator transactional;
    private final Clock clock;

    public InventoryService(InventoryRepository inventory, WarehouseGateway warehouse, ProductService products,
                            TransactionalOperator transactional, Clock clock) {
        this.inventory = inventory;
        this.warehouse = warehouse;
        this.products = products;
        this.transactional = transactional;
        this.clock = clock;
    }

    public Mono<StockItem> stock(UUID productId) {
        return inventory.findStock(productId)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Stock for product", productId)));
    }

    public Mono<StockItem> restock(UUID productId, int quantity) {
        if (quantity <= 0) {
            return Mono.error(RequestParams.invalid("quantity", "must be positive"));
        }
        return Mono.defer(() -> inventory.addOnHand(productId, quantity, clock.instant()));
    }

    /**
     * Reserves every line or none, idempotently per order.
     * <ol>
     *   <li>Replay: the order already has a reservation, so return it unchanged.</li>
     *   <li>Otherwise, in ONE transaction: reserve each line with a conditional UPDATE (in
     *       canonical product order), then insert the reservation. Any shortfall raises an
     *       error, and the error rolls back the lines already reserved.</li>
     *   <li>Two concurrent requests for the same order: the loser hits the unique constraint and
     *       rolls back, then returns the winner's reservation.</li>
     * </ol>
     */
    public Mono<Reservation> reserve(UUID orderId, List<Reservation.Line> lines) {
        return inventory.findReservationByOrder(orderId)
                .switchIfEmpty(Mono.fromCallable(() -> Reservation.create(orderId, lines, clock.instant()))
                        .onErrorMap(IllegalArgumentException.class, e -> new BusinessRuleException(e.getMessage()))
                        .flatMap(this::reserveNew))
                .onErrorResume(ConflictException.class, _ -> inventory.findReservationByOrder(orderId));
    }

    private Mono<Reservation> reserveNew(Reservation reservation) {
        // concatMap: one statement at a time, in order. A transaction is one connection, and a
        // connection runs one statement at a time anyway; flatMap would only add confusion here.
        return Flux.fromIterable(reservation.lines())
                .concatMap(line -> inventory.tryReserve(line.productId(), line.quantity(), reservation.createdAt())
                        .filter(Boolean::booleanValue)
                        .switchIfEmpty(Mono.error(() -> new InsufficientStockException(line.productId(), line.quantity()))))
                .then(inventory.insertReservation(reservation))
                .as(transactional::transactional)
                .doOnNext(r -> log.info("Reserved stock for order {} ({} lines)", r.orderId(), r.lines().size()));
    }

    /** Compensation for a failed order. Idempotent: releasing twice is a no-op. */
    @Transactional
    public Mono<Void> release(UUID orderId) {
        return inventory.findReservationByOrder(orderId)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Reservation for order", orderId)))
                .filter(r -> r.status() == ReservationStatus.ACTIVE)
                .flatMap(r -> Flux.fromIterable(r.lines())
                        .concatMap(line -> inventory.releaseReserved(line.productId(), line.quantity(), clock.instant()))
                        .then(inventory.updateReservationStatus(r.release(clock.instant()))))
                .doOnNext(r -> log.info("Released reservation for order {}", r.orderId()))
                .then();
    }

    public Mono<Reservation> reservation(UUID orderId) {
        return inventory.findReservationByOrder(orderId)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Reservation for order", orderId)));
    }

    /** Pulls the physical count from the WMS (WebClient) and stores it: a synchronous cross-system call. */
    public Mono<StockItem> syncWithWarehouse(UUID productId) {
        return products.get(productId) // in-process call into the catalog context's public use case
                .flatMap(product -> warehouse.onHand(product.sku()))
                .flatMap(onHand -> inventory.setOnHand(productId, onHand, clock.instant()));
    }

    public Flux<StockItem> lowStock(int threshold, int limit) {
        return inventory.findLowStock(threshold, limit);
    }
}
