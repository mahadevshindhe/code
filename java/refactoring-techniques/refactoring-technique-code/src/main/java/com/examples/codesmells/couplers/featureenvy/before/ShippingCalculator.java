package com.examples.codesmells.couplers.featureenvy.before;

/**
 * Smell: Feature Envy — ShippingCalculator.cost uses Parcel's data far more than its own.
 * It pulls out five getters to work out things (volume, billable weight) that belong to the parcel.
 */
public class ShippingCalculator {
    private static final double RATE_PER_KG = 2.5;

    public static class Parcel {
        private final double weightKg;
        private final double lengthCm;
        private final double widthCm;
        private final double heightCm;
        private final boolean fragile;

        public Parcel(double weightKg, double lengthCm, double widthCm, double heightCm, boolean fragile) {
            this.weightKg = weightKg;
            this.lengthCm = lengthCm;
            this.widthCm = widthCm;
            this.heightCm = heightCm;
            this.fragile = fragile;
        }

        public double getWeightKg() { return weightKg; }
        public double getLengthCm() { return lengthCm; }
        public double getWidthCm() { return widthCm; }
        public double getHeightCm() { return heightCm; }
        public boolean isFragile() { return fragile; }
    }

    public double cost(Parcel parcel) {
        double volume = parcel.getLengthCm() * parcel.getWidthCm() * parcel.getHeightCm();
        double volumetricWeight = volume / 5000;
        double billable = Math.max(parcel.getWeightKg(), volumetricWeight);
        double cost = billable * RATE_PER_KG;
        return parcel.isFragile() ? cost * 1.25 : cost;
    }
}
