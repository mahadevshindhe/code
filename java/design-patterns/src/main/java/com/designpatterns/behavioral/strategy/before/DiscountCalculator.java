package com.designpatterns.behavioral.strategy.before;

/**
 * BEFORE: every pricing rule is a branch in one method.
 * <ul>
 *   <li>A new rule (seasonal sale, coupon) means editing this class.</li>
 *   <li>Rules cannot be tested, reused or swapped independently.</li>
 * </ul>
 * Amounts are in cents to keep money exact.
 */
public class DiscountCalculator {

    public long finalPrice(String customerType, long amountCents) {
        return switch (customerType) {
            case "regular" -> amountCents;
            case "member" -> amountCents * 90 / 100;
            case "vip" -> amountCents * 80 / 100;
            default -> throw new IllegalArgumentException("Unknown customer type: " + customerType);
        };
    }
}
