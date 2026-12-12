package com.examples.codesmells.changepreventers.divergentchange.after;

/** Product keeps its data and its pricing rule. It changes only when tax rules change. */
public record Product(String name, String category, double price) {
    public double priceWithTax() {
        double rate = category.equals("food") ? 0.05 : 0.18;
        return price * (1 + rate);
    }
}
