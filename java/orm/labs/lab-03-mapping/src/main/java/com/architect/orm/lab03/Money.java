package com.architect.orm.lab03;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** Value object: no identity, immutable, stored in the owner's table. */
@Embeddable
public record Money(
        @Column(nullable = false, precision = 19, scale = 2) BigDecimal amount,
        @Column(nullable = false, length = 3) String currency) {

    public Money plus(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Cannot add " + other.currency + " to " + currency);
        }
        return new Money(amount.add(other.amount), currency);
    }

    public Money times(int quantity) {
        return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
    }
}
