package com.examples.codesmells.dispensables.comments.after;

/**
 * Fix: Extract Variable, Extract Method and Rename, plus named constants instead of magic numbers.
 * The names now say what the comments used to say, so the comments can go.
 * Comments that explain *why* something is done are still worth keeping.
 */
public class ShippingPolicy {
    private static final int GOLD_LEVEL = 3;
    private static final double FREE_SHIPPING_THRESHOLD = 50;
    private static final double MAX_FREE_WEIGHT_KG = 20;
    private static final double BASE_FEE = 4.99;
    private static final double FEE_PER_KG = 1.5;

    public double shippingCost(int customerLevel, double orderTotal, double weightKg) {
        if (qualifiesForFreeShipping(customerLevel, orderTotal, weightKg)) {
            return 0;
        }
        return BASE_FEE + weightKg * FEE_PER_KG;
    }

    private boolean qualifiesForFreeShipping(int customerLevel, double orderTotal, double weightKg) {
        boolean isGoldMember = customerLevel == GOLD_LEVEL;
        boolean isLargeOrder = orderTotal > FREE_SHIPPING_THRESHOLD;
        boolean isLightParcel = weightKg < MAX_FREE_WEIGHT_KG;
        return (isGoldMember || isLargeOrder) && isLightParcel;
    }
}
