package com.examples.codesmells.dispensables.comments.before;

/**
 * Smell: Comments — the comments explain what the code does because the code doesn't say it.
 * When the rule changes, the comment is easy to forget and ends up wrong.
 */
public class ShippingPolicy {

    // calculates shipping
    public double cost(int customerLevel, double orderTotal, double weightKg) {
        // check if free shipping applies:
        // customer must be gold (level 3) or the order must be over 50,
        // and the parcel must be lighter than 20 kg
        if ((customerLevel == 3 || orderTotal > 50) && weightKg < 20) {
            return 0;
        }
        // base fee plus 1.5 per kg
        return 4.99 + weightKg * 1.5;
    }
}
