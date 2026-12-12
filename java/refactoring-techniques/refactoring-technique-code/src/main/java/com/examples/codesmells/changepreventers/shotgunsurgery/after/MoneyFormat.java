package com.examples.codesmells.changepreventers.shotgunsurgery.after;

/**
 * Fix: Move Method / Move Field. The scattered formatting logic now lives in one class, so a change
 * to the currency format is a single edit here.
 */
public final class MoneyFormat {
    private static final String SYMBOL = "$";

    private MoneyFormat() {}

    public static String format(double amount) {
        return SYMBOL + String.format("%,.2f", amount);
    }
}
