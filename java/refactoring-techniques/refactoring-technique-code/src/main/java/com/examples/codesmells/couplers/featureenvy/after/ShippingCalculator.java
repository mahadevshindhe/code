package com.examples.codesmells.couplers.featureenvy.after;

/**
 * Fix: Extract Method, then Move Method. The part that envied Parcel (billable weight) moves into
 * Parcel. The calculator keeps only what belongs to it: the rate and the fragile surcharge.
 */
public class ShippingCalculator {
    private static final double RATE_PER_KG = 2.5;

    public record Parcel(double weightKg, double lengthCm, double widthCm, double heightCm, boolean fragile) {
        private static final double VOLUMETRIC_DIVISOR = 5000;

        public double volume() {
            return lengthCm * widthCm * heightCm;
        }

        public double billableWeightKg() {
            return Math.max(weightKg, volume() / VOLUMETRIC_DIVISOR);
        }
    }

    public double cost(Parcel parcel) {
        double cost = parcel.billableWeightKg() * RATE_PER_KG;
        return parcel.fragile() ? cost * 1.25 : cost;
    }
}
