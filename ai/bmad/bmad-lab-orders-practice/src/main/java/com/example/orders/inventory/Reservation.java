package com.example.orders.inventory;

import java.util.Map;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory_reservation")
class Reservation {

    enum State { HELD }

    @Id
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    private State state;

    @ElementCollection
    @CollectionTable(name = "inventory_reservation_line", joinColumns = @JoinColumn(name = "order_id"))
    @MapKeyColumn(name = "sku")
    @Column(name = "quantity")
    private Map<String, Integer> quantities;

    protected Reservation() {
    }

    Reservation(UUID orderId, Map<String, Integer> quantities) {
        this.orderId = orderId;
        this.state = State.HELD;
        this.quantities = quantities;
    }
}
