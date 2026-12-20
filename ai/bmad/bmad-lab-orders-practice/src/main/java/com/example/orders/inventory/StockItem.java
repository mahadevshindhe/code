package com.example.orders.inventory;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory_stock_item")
class StockItem {

    @Id
    private String sku;
    private String name;
    private BigDecimal unitPrice;
    private int available;

    protected StockItem() {
    }

    String sku() {
        return sku;
    }

    BigDecimal unitPrice() {
        return unitPrice;
    }
}
