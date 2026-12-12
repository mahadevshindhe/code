package com.examples.codesmells.bloaters.primitiveobsession.after;

import java.math.BigDecimal;
import java.util.Currency;

/** Replace Data Value with Object: the amount and its currency are kept together, and mixing currencies fails. */
public record Money(BigDecimal amount, Currency currency) {

    public Money times(double factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)), currency);
    }

    public Money plus(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Currency mismatch: " + currency + " vs " + other.currency);
        }
        return new Money(amount.add(other.amount), currency);
    }

    @Override
    public String toString() {
        return amount + " " + currency.getCurrencyCode();
    }
}
