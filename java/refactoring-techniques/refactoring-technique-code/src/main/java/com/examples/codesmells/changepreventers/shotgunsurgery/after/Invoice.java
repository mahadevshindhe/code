package com.examples.codesmells.changepreventers.shotgunsurgery.after;

public class Invoice {
    private final double total;

    public Invoice(double total) {
        this.total = total;
    }

    public String totalText() {
        return "Total due: " + MoneyFormat.format(total);
    }
}
