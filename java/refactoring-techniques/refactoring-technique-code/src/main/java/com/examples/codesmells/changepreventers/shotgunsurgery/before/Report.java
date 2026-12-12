package com.examples.codesmells.changepreventers.shotgunsurgery.before;

/** Smell: Shotgun Surgery — a third copy, and no compiler error tells you to update it. */
public class Report {
    public String line(String label, double amount) {
        return label + ": $" + String.format("%,.2f", amount);
    }
}
