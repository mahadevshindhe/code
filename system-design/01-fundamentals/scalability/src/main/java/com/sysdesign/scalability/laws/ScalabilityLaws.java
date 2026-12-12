package com.sysdesign.scalability.laws;

/**
 * The two formulas architects use to predict how far adding resources helps.
 */
public final class ScalabilityLaws {

    private ScalabilityLaws() {}

    /**
     * Amdahl's Law: speedup with {@code n} workers when {@code serialFraction} of the work cannot run in parallel.
     * <pre>S(n) = 1 / (s + (1 - s) / n)</pre>
     * Upper bound as n grows: 1 / s. With 5% serial work, you can never get past 20x.
     */
    public static double amdahlSpeedup(double serialFraction, int n) {
        requireFraction(serialFraction, "serialFraction");
        if (n < 1) throw new IllegalArgumentException("n must be >= 1");
        return 1.0 / (serialFraction + (1 - serialFraction) / n);
    }

    /**
     * Universal Scalability Law (Neil Gunther): adds the cost of keeping nodes coordinated.
     * <pre>C(n) = n / (1 + alpha(n - 1) + beta * n(n - 1))</pre>
     * alpha = contention (queueing on shared resources such as locks or a DB primary),
     * beta = coherency (crosstalk such as cache invalidation or distributed locks).
     * When beta is above 0, throughput reaches a peak and then goes DOWN as you add nodes.
     */
    public static double uslCapacity(double alpha, double beta, int n) {
        requireFraction(alpha, "alpha");
        if (beta < 0) throw new IllegalArgumentException("beta must be >= 0");
        if (n < 1) throw new IllegalArgumentException("n must be >= 1");
        return n / (1 + alpha * (n - 1) + beta * n * (double) (n - 1));
    }

    /** Node count with the highest USL throughput: sqrt((1 - alpha) / beta). */
    public static int uslPeakNodes(double alpha, double beta) {
        if (beta <= 0) return Integer.MAX_VALUE; // no coherency cost: no peak
        return (int) Math.floor(Math.sqrt((1 - alpha) / beta));
    }

    private static void requireFraction(double v, String name) {
        if (v < 0 || v > 1) throw new IllegalArgumentException(name + " must be in [0, 1]");
    }
}
