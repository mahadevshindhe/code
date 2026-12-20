package com.example.orders.ordering;

import java.math.BigDecimal;

import jakarta.persistence.Embeddable;

@Embeddable
record OrderLine(String sku, int quantity, BigDecimal unitPrice) {

    BigDecimal total() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
