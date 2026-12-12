package com.sysdesign.estimation;

import com.sysdesign.estimation.CapacityEstimator.Inputs;

import java.util.Arrays;
import java.util.Comparator;

import static com.sysdesign.estimation.Units.KB;
import static com.sysdesign.estimation.Units.MB;

/** Worked estimates for three common interview systems, plus the reference numbers. */
public class EstimationDemo {

    /** 20M DAU, 5 new short URLs and 50 redirects per user per day, kept 5 years. */
    public static final Inputs URL_SHORTENER = new Inputs(
            20_000_000, 5, 50, 500, 500, 5, 3, 3, 2_000, 0.6, 0.2);

    /** 50M DAU, 1 upload per 5 users per day (2 MB, all sizes), 30 feed images viewed (200 KB), kept 10 years. */
    public static final Inputs PHOTO_SHARING = new Inputs(
            50_000_000, 0.2, 30, 2 * MB, 200 * KB, 10, 3, 3, 500, 0.6, 0.2);

    /** 100M DAU, 40 messages sent and 40 received per user per day (100 B), kept 1 year. */
    public static final Inputs CHAT = new Inputs(
            100_000_000, 40, 40, 100, 100, 1, 3, 3, 5_000, 0.6, 0.2);

    public static void main(String[] args) {
        rulesOfThumb();
        latencyNumbers();
        System.out.println();
        System.out.println(CapacityEstimator.estimate(URL_SHORTENER).report("URL shortener"));
        System.out.println(CapacityEstimator.estimate(PHOTO_SHARING).report("Photo sharing"));
        System.out.println(CapacityEstimator.estimate(CHAT).report("Chat"));
    }

    static void rulesOfThumb() {
        System.out.println("=== Rules of thumb ===");
        for (long perDay : new long[]{1_000_000, 10_000_000, 100_000_000, 1_000_000_000}) {
            System.out.printf("%5s requests/day ~ %,6d req/s average%n", Units.count(perDay), perDay / Units.SECONDS_PER_DAY);
        }
        System.out.println("1 KB x 1M per day = 1 GB/day ~ 365 GB/year");
    }

    static void latencyNumbers() {
        System.out.println("\n=== Latency numbers (sorted) ===");
        Arrays.stream(LatencyNumbers.values())
                .sorted(Comparator.comparingLong(LatencyNumbers::nanos))
                .forEach(l -> System.out.printf("%-42s %10s%n", l.description(), l.human()));
    }
}
