package com.architect.orm.lab03;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class OrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    /** Owning side: this field, not PurchaseOrder.lines, decides the foreign key value. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PurchaseOrder order;

    private String sku;

    private int quantity;

    @Embedded
    private Money unitPrice;

    protected OrderLine() {
    }

    OrderLine(PurchaseOrder order, String sku, int quantity, Money unitPrice) {
        this.order = order;
        this.sku = sku;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public String getSku() {
        return sku;
    }

    public Money subtotal() {
        return unitPrice.times(quantity);
    }
}
