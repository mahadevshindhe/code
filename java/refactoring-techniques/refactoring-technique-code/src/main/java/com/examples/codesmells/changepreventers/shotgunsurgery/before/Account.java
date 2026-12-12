package com.examples.codesmells.changepreventers.shotgunsurgery.before;

/**
 * Smell: Shotgun Surgery — the money format ("$" + two decimals) is copied into Account, Invoice and
 * Report. Switching to another currency, or to a different rounding, means editing all three
 * classes, and missing one gives inconsistent output.
 */
public class Account {
    private final double balance;

    public Account(double balance) {
        this.balance = balance;
    }

    public String balanceText() {
        return "Balance: $" + String.format("%,.2f", balance);
    }
}
