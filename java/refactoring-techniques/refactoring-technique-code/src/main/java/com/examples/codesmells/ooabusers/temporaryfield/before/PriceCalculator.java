package com.examples.codesmells.ooabusers.temporaryfield.before;

import java.util.List;

/**
 * Smell: Temporary Field — subtotal, discountRate and shipping are fields, but they only hold
 * meaningful values while total() runs. The rest of the time they are 0 or left over from the
 * last call, and a reader has to work out when it is safe to read them.
 */
public class PriceCalculator {
    private final List<Double> itemPrices;

    // Only valid during total()
    private double subtotal;
    private double discountRate;
    private double shipping;

    public PriceCalculator(List<Double> itemPrices) {
        this.itemPrices = itemPrices;
    }

    public double total() {
        subtotal = 0;
        for (double price : itemPrices) {
            subtotal += price;
        }
        discountRate = subtotal > 100 ? 0.10 : 0.0;
        shipping = subtotal > 50 ? 0 : 5.0;
        return subtotal * (1 - discountRate) + shipping;
    }

    public String summary() {
        // Bug waiting to happen: subtotal is 0 unless total() has already run.
        return itemPrices.size() + " items, subtotal " + subtotal;
    }
}
