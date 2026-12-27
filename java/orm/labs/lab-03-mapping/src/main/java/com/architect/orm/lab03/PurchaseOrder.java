package com.architect.orm.lab03;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Aggregate root: lines are created, changed and deleted only through this class. */
@Entity
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    /** Another aggregate, referenced by id instead of by @ManyToOne. */
    private Long customerId;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderLine> lines = new ArrayList<>();

    protected PurchaseOrder() {
    }

    public PurchaseOrder(Long customerId) {
        this.customerId = customerId;
    }

    public void addLine(String sku, int quantity, Money unitPrice) {
        lines.add(new OrderLine(this, sku, quantity, unitPrice));
    }

    public void removeLine(String sku) {
        lines.removeIf(line -> line.getSku().equals(sku));
    }

    public Money total() {
        return lines.stream()
                .map(OrderLine::subtotal)
                .reduce(Money::plus)
                .orElseThrow(() -> new IllegalStateException("Order has no lines"));
    }

    public Long getId() {
        return id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public List<OrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
