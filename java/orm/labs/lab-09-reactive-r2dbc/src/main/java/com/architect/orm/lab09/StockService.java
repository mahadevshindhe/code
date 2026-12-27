package com.architect.orm.lab09;

import java.time.Duration;
import java.util.List;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

@Service
public class StockService {

    public record StockView(StockItem item, List<Reservation> reservations) {
    }

    private final StockItemRepository items;
    private final ReservationRepository reservations;
    private final TransactionalOperator transaction;

    public StockService(StockItemRepository items, ReservationRepository reservations,
                        TransactionalOperator transaction) {
        this.items = items;
        this.reservations = reservations;
        this.transaction = transaction;
    }

    /** The retry sits outside the transaction, so every attempt re-reads the item in a new one. */
    public Mono<Reservation> reserve(String sku, int quantity) {
        return items.findBySku(sku)
                .switchIfEmpty(Mono.error(() -> new IllegalArgumentException("Unknown SKU " + sku)))
                .map(item -> item.take(quantity))
                .flatMap(items::save)
                .flatMap(item -> reservations.save(new Reservation(null, item.id(), quantity)))
                .as(transaction::transactional)
                .retryWhen(Retry.backoff(50, Duration.ofMillis(5))
                        .maxBackoff(Duration.ofMillis(100))
                        .filter(OptimisticLockingFailureException.class::isInstance));
    }

    /** What an ORM would hide behind item.getReservations() is a visible second query here. */
    public Mono<StockView> view(String sku) {
        return items.findBySku(sku)
                .flatMap(item -> reservations.findByStockItemId(item.id())
                        .collectList()
                        .map(found -> new StockView(item, found)));
    }
}
