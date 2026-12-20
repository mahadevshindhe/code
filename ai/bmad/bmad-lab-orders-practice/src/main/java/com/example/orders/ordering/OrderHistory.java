package com.example.orders.ordering;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One state change of an order: what it became, why and when (INV-5). */
@Entity
@Table(name = "ordering_order_history")
class OrderHistory {

    @Id
    private UUID id;
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    private OrderState state;

    private String reason;
    private Instant occurredAt;

    protected OrderHistory() {
    }

    OrderHistory(Order order, String reason, Instant occurredAt) {
        this.id = UUID.randomUUID();
        this.orderId = order.id();
        this.state = order.state();
        this.reason = reason;
        this.occurredAt = occurredAt;
    }
}
