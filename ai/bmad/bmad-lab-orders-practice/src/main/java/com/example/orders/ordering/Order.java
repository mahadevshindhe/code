package com.example.orders.ordering;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "ordering_order")
class Order {

    @Id
    private UUID id;
    private String customerId;

    @Enumerated(EnumType.STRING)
    private OrderState state;

    private BigDecimal total;

    @ElementCollection
    @CollectionTable(name = "ordering_order_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderBy("sku")
    private List<OrderLine> lines;

    protected Order() {
    }

    Order(UUID id, String customerId, List<OrderLine> lines) {
        this.id = id;
        this.customerId = customerId;
        this.state = OrderState.PLACED;
        this.lines = lines;
        this.total = lines.stream().map(OrderLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    UUID id() {
        return id;
    }

    OrderState state() {
        return state;
    }

    BigDecimal total() {
        return total;
    }

    List<OrderLine> lines() {
        return lines;
    }
}
