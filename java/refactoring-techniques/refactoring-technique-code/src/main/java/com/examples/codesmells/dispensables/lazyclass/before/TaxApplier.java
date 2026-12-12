package com.examples.codesmells.dispensables.lazyclass.before;

/**
 * Smell: Lazy Class — a whole class for one line of arithmetic, used in just one place.
 * It adds a file and a level of indirection, and does almost nothing.
 */
public class TaxApplier {
    public double apply(double amount) {
        return amount * 1.2;
    }
}
