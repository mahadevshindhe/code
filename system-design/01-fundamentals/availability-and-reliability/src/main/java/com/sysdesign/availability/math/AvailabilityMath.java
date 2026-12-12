package com.sysdesign.availability.math;

import java.time.Duration;
import java.util.Arrays;

/** The arithmetic behind "nines", SLAs and redundancy decisions. */
public final class AvailabilityMath {

    private static final Duration YEAR = Duration.ofDays(365);
    private static final Duration MONTH = Duration.ofDays(30);

    private AvailabilityMath() {}

    public static Duration allowedDowntimePerYear(double availability) {
        return downtime(availability, YEAR);
    }

    public static Duration allowedDowntimePerMonth(double availability) {
        return downtime(availability, MONTH);
    }

    /** Error budget: how much unavailability (or how many failed requests) the SLO allows in a window. */
    public static Duration downtime(double availability, Duration window) {
        requireProbability(availability);
        return Duration.ofMillis(Math.round(window.toMillis() * (1 - availability)));
    }

    /**
     * Components in series (a request needs ALL of them): A = A1 × A2 × … × An.
     * Every dependency LOWERS availability: five 99.9% services in a chain give 99.5%.
     */
    public static double serial(double... availabilities) {
        Arrays.stream(availabilities).forEach(AvailabilityMath::requireProbability);
        return Arrays.stream(availabilities).reduce(1.0, (a, b) -> a * b);
    }

    /**
     * Redundant copies in parallel (a request needs ANY one): A = 1 − (1 − a)^n.
     * Assumes failures are independent; shared power, network, deploys or bugs break that assumption.
     */
    public static double redundant(double availability, int copies) {
        requireProbability(availability);
        if (copies < 1) throw new IllegalArgumentException("copies must be >= 1");
        return 1 - Math.pow(1 - availability, copies);
    }

    /** Steady-state availability = MTBF / (MTBF + MTTR). Faster recovery helps as much as fewer failures. */
    public static double fromMtbfMttr(Duration meanTimeBetweenFailures, Duration meanTimeToRepair) {
        double up = meanTimeBetweenFailures.toMillis(), down = meanTimeToRepair.toMillis();
        return up / (up + down);
    }

    /** 0.999 -> 3.0 nines. */
    public static double nines(double availability) {
        requireProbability(availability);
        return -Math.log10(1 - availability);
    }

    private static void requireProbability(double a) {
        if (a < 0 || a > 1) throw new IllegalArgumentException("availability must be in [0, 1]: " + a);
    }
}
