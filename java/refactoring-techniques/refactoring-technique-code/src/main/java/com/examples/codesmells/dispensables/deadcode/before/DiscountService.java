package com.examples.codesmells.dispensables.deadcode.before;

/**
 * Smell: Dead Code — a method nobody calls, a parameter that is never read, a variable that is
 * never used, and a branch that can never run. Each one costs reading time and creates doubt.
 */
public class DiscountService {
    private static final boolean LEGACY_MODE = false;

    public double discount(double total, String couponCode) { // couponCode is never used
        double unused = total * 0.5;                          // never read
        if (LEGACY_MODE) {                                    // always false
            return total * 0.25;
        }
        return total > 100 ? total * 0.1 : 0;
    }

    // Was used by the old checkout page, which was removed two releases ago.
    public double oldHolidayDiscount(double total) {
        return total * 0.3;
    }
}
