package com.sysdesign.latency;

import com.sysdesign.latency.batching.BatchCostModel;
import com.sysdesign.latency.batching.MicroBatcher;
import com.sysdesign.latency.fanout.FanOutClient;
import com.sysdesign.latency.percentiles.LatencyStats;
import com.sysdesign.latency.queueing.QueueingMath;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Runs every latency/throughput scenario in order. */
public class LatencyDemo {

    public static void main(String[] args) throws Exception {
        percentiles();
        littlesLaw();
        utilizationCurve();
        tailAmplification();
        batching();
        fanOut();
    }

    static void percentiles() {
        header("1. Averages hide the tail");
        Random rnd = new Random(42);
        long[] samples = new long[10_000];
        for (int i = 0; i < samples.length; i++) {
            // 98% fast (8-15 ms), 1.5% GC pause / slow query (200-400 ms), 0.5% timeout-ish (1-2 s)
            double r = rnd.nextDouble();
            samples[i] = r < 0.98 ? 8 + rnd.nextInt(8) : r < 0.995 ? 200 + rnd.nextInt(200) : 1000 + rnd.nextInt(1000);
        }
        System.out.println(LatencyStats.of(samples));
        System.out.println("-> The mean looks fine; p99 shows 1 in 100 users waiting several hundred ms.");
    }

    static void littlesLaw() {
        header("2. Little's Law: sizing pools");
        double rps = 2_000, latency = 0.050;
        double inFlight = QueueingMath.concurrencyNeeded(rps, latency);
        System.out.printf("2,000 req/s x 50 ms = %.0f requests in flight -> at least %.0f threads/connections%n",
                inFlight, inFlight);
        System.out.printf("A pool of 200 threads at 50 ms per request caps out at %.0f req/s%n",
                QueueingMath.maxThroughput(200, latency));
        System.out.printf("Same pool, downstream slows to 500 ms: %.0f req/s (throughput falls 10x)%n",
                QueueingMath.maxThroughput(200, 0.5));
    }

    static void utilizationCurve() {
        header("3. Latency explodes near 100% utilization (service time 10 ms)");
        for (double u : new double[]{0.1, 0.5, 0.7, 0.8, 0.9, 0.95, 0.99}) {
            System.out.printf("utilization %3.0f%% -> avg response %6.1f ms%n", u * 100, QueueingMath.responseTime(10, u));
        }
    }

    static void tailAmplification() {
        header("4. Fan-out amplifies tail latency (each backend slow 1% of the time)");
        for (int n : new int[]{1, 10, 50, 100}) {
            System.out.printf("fan-out %3d -> %4.1f%% of user requests are slow%n", n, QueueingMath.probabilityAnySlow(0.01, n) * 100);
        }
    }

    static void batching() {
        header("5. Batching: throughput up, latency up (5 ms per call + 0.1 ms per item, 1,000 items/s arriving)");
        var model = new BatchCostModel(5, 0.1);
        System.out.println("batch | items/s per sender | avg item latency");
        for (int b : new int[]{1, 10, 50, 100, 500}) {
            System.out.printf("%5d | %18.0f | %13.1f ms%n", b, model.throughputPerSec(b), model.avgItemLatencyMs(b, 1000));
        }

        AtomicInteger flushes = new AtomicInteger();
        try (var batcher = new MicroBatcher<Integer>(100, Duration.ofMillis(20), batch -> flushes.incrementAndGet())) {
            for (int i = 0; i < 1_000; i++) batcher.add(i);
        }
        System.out.println("MicroBatcher: 1,000 items sent in " + flushes.get() + " calls instead of 1,000");
    }

    static void fanOut() {
        header("6. Sequential vs parallel vs hedged calls");
        List<Supplier<String>> calls = List.of(
                () -> slow("price", 80), () -> slow("stock", 120), () -> slow("reviews", 100));
        try (var client = new FanOutClient()) {
            client.parallel(List.of(() -> "warm-up")); // first use of virtual threads/CompletableFuture is slow: keep it out of the timing
            long t = System.nanoTime();
            client.sequential(calls);
            System.out.printf("sequential: %d ms (sum)%n", ms(t));
            t = System.nanoTime();
            client.parallel(calls);
            System.out.printf("parallel  : %d ms (slowest)%n", ms(t));

            AtomicInteger attempt = new AtomicInteger();
            // the first attempt hits a slow replica (1 s); the hedge after 50 ms hits a fast one
            Supplier<String> flaky = () -> slow("profile", attempt.getAndIncrement() == 0 ? 1_000 : 30);
            t = System.nanoTime();
            client.hedged(flaky, Duration.ofMillis(50));
            System.out.printf("hedged    : %d ms instead of ~1000 ms%n", ms(t));
        }
    }

    private static String slow(String name, long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return name;
    }

    private static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static void header(String title) {
        System.out.println("\n=== " + title + " ===");
    }
}
