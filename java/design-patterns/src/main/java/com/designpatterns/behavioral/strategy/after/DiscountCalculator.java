package com.designpatterns.behavioral.strategy.after;

/** The context: works with whatever strategy it is given. */
public class DiscountCalculator {

    private DiscountStrategy strategy;

    public DiscountCalculator(DiscountStrategy strategy) {
        this.strategy = strategy;
    }

    public void setStrategy(DiscountStrategy strategy) {
        this.strategy = strategy;
    }

    public long finalPrice(long amountCents) {
        return strategy.apply(amountCents);
    }
}
