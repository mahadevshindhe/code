package com.examples.codesmells.bloaters.longmethod.after;

import java.util.List;

/**
 * Fix: Extract Method — each commented section becomes a small method named after the comment.
 * printOwing now reads like a summary of the steps.
 */
public class OrderPrinter {

    public record Order(String customer, List<Double> amounts) {}

    public void printOwing(Order order) {
        printBanner();
        printDetails(order.customer(), outstanding(order));
    }

    private void printBanner() {
        System.out.println("*************************");
        System.out.println("***** Customer Owes *****");
        System.out.println("*************************");
    }

    private double outstanding(Order order) {
        return order.amounts().stream().mapToDouble(Double::doubleValue).sum();
    }

    private void printDetails(String customer, double outstanding) {
        System.out.println("name: " + customer);
        System.out.println("amount: " + outstanding);
    }
}
