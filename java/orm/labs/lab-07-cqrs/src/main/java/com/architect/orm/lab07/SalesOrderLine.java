package com.architect.orm.lab07;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;

@Entity
class SalesOrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SalesOrder salesOrder;

    private String sku;

    private int quantity;

    private BigDecimal unitPrice;

    protected SalesOrderLine() {
    }

    SalesOrderLine(SalesOrder salesOrder, String sku, int quantity, BigDecimal unitPrice) {
        this.salesOrder = salesOrder;
        this.sku = sku;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }
}
