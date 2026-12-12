package com.examples.codesmells.dispensables.deadcode.after;

/**
 * Fix: delete it. That means Remove Parameter, and deleting the unused variable, the unreachable
 * branch and its flag, and the uncalled method. Version control keeps the old code if it is ever needed.
 */
public class DiscountService {
    public double discount(double total) {
        return total > 100 ? total * 0.1 : 0;
    }
}
