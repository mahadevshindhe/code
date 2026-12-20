package com.example.orders.inventory;

import java.math.BigDecimal;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The only way other modules may use stock. */
@Service
public class Inventory {

    private final StockItemRepository stock;
    private final ReservationRepository reservations;

    Inventory(StockItemRepository stock, ReservationRepository reservations) {
        this.stock = stock;
        this.reservations = reservations;
    }

    /**
     * Holds every requested unit for the order, or throws so the caller's transaction undoes all of them.
     *
     * @param quantities units wanted, by SKU
     * @return the current unit price, by SKU
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<String, BigDecimal> reserve(UUID orderId, Map<String, Integer> quantities) {
        Map<String, BigDecimal> prices = stock.findAllById(quantities.keySet()).stream()
                .collect(Collectors.toMap(StockItem::sku, StockItem::unitPrice));
        // Checked before any stock, so an invalid order gets the same answer whatever else is short.
        for (String sku : quantities.keySet()) {
            if (!prices.containsKey(sku)) {
                throw new UnknownProductException(sku);
            }
        }
        // Every order takes rows in the same SKU order, so two orders cannot deadlock.
        new TreeMap<>(quantities).forEach((sku, quantity) -> {
            if (stock.take(sku, quantity) == 0) {
                throw new InsufficientStockException(sku);
            }
        });
        reservations.save(new Reservation(orderId, quantities));
        return prices;
    }
}
