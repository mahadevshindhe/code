package com.architect.orm.lab07;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Write model: exists to protect the rules, so it exposes behaviour rather than setters. */
@Entity
public class SalesOrder {

    public enum Status { DRAFT, CONFIRMED }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    private String customer;

    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;

    @OneToMany(mappedBy = "salesOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesOrderLine> lines = new ArrayList<>();

    protected SalesOrder() {
    }

    public SalesOrder(String customer) {
        this.customer = customer;
    }

    public void addLine(String sku, int quantity, BigDecimal unitPrice) {
        if (status != Status.DRAFT) {
            throw new IllegalStateException("A confirmed order cannot change");
        }
        lines.add(new SalesOrderLine(this, sku, quantity, unitPrice));
    }

    public void confirm() {
        if (lines.isEmpty()) {
            throw new IllegalStateException("An empty order cannot be confirmed");
        }
        status = Status.CONFIRMED;
    }

    public Long getId() {
        return id;
    }
}
