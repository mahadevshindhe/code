package com.sysdesign.availability;

import com.sysdesign.availability.degradation.GracefulDegradation;
import com.sysdesign.availability.failover.FailoverClient;
import com.sysdesign.availability.math.AvailabilityMath;
import com.sysdesign.availability.retry.RetryPolicy;

import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs every availability scenario in order. */
public class AvailabilityDemo {

    public static void main(String[] args) throws Exception {
        nines();
        composition();
        mttr();
        failover();
        retry();
        degradation();
    }

    static void nines() {
        header("1. The nines");
        for (double a : new double[]{0.99, 0.995, 0.999, 0.9995, 0.9999, 0.99999}) {
            System.out.printf("%-8s -> %-14s downtime/year, %-12s downtime/month%n",
                    java.math.BigDecimal.valueOf(a).movePointRight(2).stripTrailingZeros().toPlainString() + "%",
                    human(AvailabilityMath.allowedDowntimePerYear(a)), human(AvailabilityMath.allowedDowntimePerMonth(a)));
        }
    }

    static void composition() {
        header("2. Dependencies in series lower availability; redundancy raises it");
        System.out.printf("Gateway -> Order -> Payment -> Inventory -> DB, each 99.9%%: %.3f%%%n",
                AvailabilityMath.serial(0.999, 0.999, 0.999, 0.999, 0.999) * 100);
        for (int n = 1; n <= 3; n++) {
            System.out.printf("%d instance(s) of a 99%% component: %.4f%%%n", n, AvailabilityMath.redundant(0.99, n) * 100);
        }
        double app = AvailabilityMath.redundant(0.99, 3);
        double db = AvailabilityMath.redundant(0.995, 2);
        System.out.printf("LB (99.99%%) -> 3 app instances -> DB primary + standby: %.4f%%%n",
                AvailabilityMath.serial(0.9999, app, db) * 100);
    }

    static void mttr() {
        header("3. MTTR matters as much as MTBF (one failure a month)");
        for (Duration repair : List.of(Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofMinutes(2))) {
            System.out.printf("MTTR %-6s -> %.3f%%%n", human(repair),
                    AvailabilityMath.fromMtbfMttr(Duration.ofDays(30), repair) * 100);
        }
        System.out.println("-> Fast detection, automated failover and quick rollback buy more nines than rarer failures.");
    }

    static void failover() {
        header("4. Failover with passive health checks (eject after 2 consecutive failures)");
        Set<String> down = Set.of("az-b");
        var client = new FailoverClient<>(List.of("az-a", "az-b", "az-c"), 2, Duration.ofSeconds(30), Clock.systemUTC());
        for (int i = 1; i <= 6; i++) {
            String served = client.call(ep -> {
                if (down.contains(ep)) throw new UncheckedIOException(new java.io.IOException(ep + " connection refused"));
                return ep;
            });
            System.out.println("request " + i + " served by " + served + "   healthy=" + client.healthyEndpoints());
        }
    }

    static void retry() throws Exception {
        header("5. Retry with exponential backoff + full jitter");
        AtomicInteger calls = new AtomicInteger();
        var policy = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofSeconds(2),
                e -> e instanceof IllegalStateException, new Random(7), d -> { });
        String result = policy.execute(() -> {
            if (calls.incrementAndGet() < 4) throw new IllegalStateException("503 Service Unavailable");
            return "200 OK";
        });
        System.out.println(result + " after " + calls.get() + " attempts; waits between attempts: "
                + policy.delaysUsed().stream().map(d -> d.toMillis() + "ms").toList());
        System.out.println("-> Waits grow (cap 100, 200, 400 ms) and are random, so clients don't retry in lockstep.");
    }

    static void degradation() {
        header("6. Graceful degradation: timeout + fallback");
        try (var g = new GracefulDegradation()) {
            var ok = g.call(() -> List.of("headphones", "case"), Duration.ofMillis(200), () -> List.of("best-sellers"));
            var slow = g.call(() -> { sleep(2_000); return List.of("late"); }, Duration.ofMillis(200), () -> List.of("best-sellers"));
            var broken = g.call(() -> { throw new IllegalStateException("recommendations down"); }, Duration.ofMillis(200), () -> List.of("best-sellers"));
            System.out.println("healthy : " + ok);
            System.out.println("slow    : " + slow);
            System.out.println("failing : " + broken);
        }
    }

    private static String human(Duration d) {
        if (d.toDays() >= 1) return "%.1f days".formatted(d.toHours() / 24.0);
        if (d.toHours() >= 1) return "%.1f h".formatted(d.toMinutes() / 60.0);
        if (d.toMinutes() >= 1) return "%.1f min".formatted(d.toSeconds() / 60.0);
        return d.toSeconds() + " s";
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void header(String title) {
        System.out.println("\n=== " + title + " ===");
    }
}
