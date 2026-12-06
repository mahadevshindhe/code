package com.designpatterns.behavioral.strategy.after;

/**
 * AFTER: each pricing rule is an interchangeable strategy.
 * Being a functional interface, a new rule can be a one-line lambda.
 * Amounts are in cents to keep money exact.
 */
@FunctionalInterface
public interface DiscountStrategy {

    long apply(long amountCents);

    DiscountStrategy NONE = amount -> amount;
    DiscountStrategy MEMBER = amount -> amount * 90 / 100;
    DiscountStrategy VIP = amount -> amount * 80 / 100;
}
