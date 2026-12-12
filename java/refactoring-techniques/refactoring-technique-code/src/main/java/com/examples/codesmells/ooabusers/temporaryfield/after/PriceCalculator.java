package com.examples.codesmells.ooabusers.temporaryfield.after;

import java.util.List;

/**
 * Fix: Replace Method with Method Object (a form of Extract Class). The temporary values move into
 * TotalComputation, which sets every field in its constructor, so none of them can be read
 * before it has a value. PriceCalculator keeps only its real state.
 */
public class PriceCalculator {
    private final List<Double> itemPrices;

    public PriceCalculator(List<Double> itemPrices) {
        this.itemPrices = itemPrices;
    }

    public double total() {
        return new TotalComputation(itemPrices).total();
    }

    public String summary() {
        return itemPrices.size() + " items, subtotal " + new TotalComputation(itemPrices).subtotal;
    }

    private static final class TotalComputation {
        private final double subtotal;
        private final double discountRate;
        private final double shipping;

        TotalComputation(List<Double> itemPrices) {
            subtotal = itemPrices.stream().mapToDouble(Double::doubleValue).sum();
            discountRate = subtotal > 100 ? 0.10 : 0.0;
            shipping = subtotal > 50 ? 0 : 5.0;
        }

        double total() {
            return subtotal * (1 - discountRate) + shipping;
        }
    }
}
