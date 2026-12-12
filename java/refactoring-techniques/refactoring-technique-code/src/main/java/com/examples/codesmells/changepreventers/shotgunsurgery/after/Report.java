package com.examples.codesmells.changepreventers.shotgunsurgery.after;

public class Report {
    public String line(String label, double amount) {
        return label + ": " + MoneyFormat.format(amount);
    }
}
