package com.examples.codesmells.bloaters.longmethod.before;

import java.util.List;

/**
 * Smell: Long Method — one method prints a banner, calculates the amount owed and prints the details.
 * You need a comment to tell the sections apart.
 */
public class OrderPrinter {

    public record Order(String customer, List<Double> amounts) {}

    public void printOwing(Order order) {
        // print banner
        System.out.println("*************************");
        System.out.println("***** Customer Owes *****");
        System.out.println("*************************");

        // calculate outstanding
        double outstanding = 0.0;
        for (double amount : order.amounts()) {
            outstanding += amount;
        }

        // print details
        System.out.println("name: " + order.customer());
        System.out.println("amount: " + outstanding);
    }
}
