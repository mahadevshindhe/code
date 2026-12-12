package com.examples.codesmells.changepreventers.shotgunsurgery.after;

public class Account {
    private final double balance;

    public Account(double balance) {
        this.balance = balance;
    }

    public String balanceText() {
        return "Balance: " + MoneyFormat.format(balance);
    }
}
