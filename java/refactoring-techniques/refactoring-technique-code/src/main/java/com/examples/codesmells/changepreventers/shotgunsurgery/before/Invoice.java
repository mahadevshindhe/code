package com.examples.codesmells.changepreventers.shotgunsurgery.before;

/** Smell: Shotgun Surgery — a second copy of the money format. */
public class Invoice {
    private final double total;

    public Invoice(double total) {
        this.total = total;
    }

    public String totalText() {
        return "Total due: $" + String.format("%,.2f", total);
    }
}
