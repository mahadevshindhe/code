package com.sysdesign.latency;

import com.sysdesign.latency.batching.BatchCostModel;
import com.sysdesign.latency.batching.MicroBatcher;
import com.sysdesign.latency.fanout.FanOutClient;
import com.sysdesign.latency.percentiles.LatencyStats;
import com.sysdesign.latency.queueing.QueueingMath;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

class LatencyTest {

    @Test
    void percentilesUseNearestRank() {
        long[] oneToHundred = LongStream.rangeClosed(1, 100).toArray();
        var stats = LatencyStats.of(oneToHundred);
        assertEquals(50, stats.p50());
        assertEquals(95, stats.p95());
        assertEquals(99, stats.p99());
        assertEquals(100, stats.p999());
        assertEquals(100, stats.max());
        assertEquals(50.5, stats.mean(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> LatencyStats.of(new long[0]));
    }

    @Test
    void meanHidesTail() {
        long[] samples = new long[100];
        java.util.Arrays.fill(samples, 10);
        samples[99] = 2_000;
        var stats = LatencyStats.of(samples);
        assertEquals(29.9, stats.mean(), 1e-9);
        assertEquals(10, stats.p99());
        assertEquals(2_000, stats.max());
    }

    @Test
    void littlesLaw() {
        assertEquals(100, QueueingMath.concurrencyNeeded(2_000, 0.05), 1e-9);
        assertEquals(4_000, QueueingMath.maxThroughput(200, 0.05), 1e-9);
    }

    @Test
    void responseTimeGrowsSharplyWithUtilization() {
        assertEquals(20, QueueingMath.responseTime(10, 0.5), 1e-9);
        assertEquals(100, QueueingMath.responseTime(10, 0.9), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> QueueingMath.responseTime(10, 1.0));
    }

    @Test
    void fanOutAmplifiesTail() {
        assertEquals(0.01, QueueingMath.probabilityAnySlow(0.01, 1), 1e-9);
        assertEquals(0.634, QueueingMath.probabilityAnySlow(0.01, 100), 1e-3);
    }

    @Test
    void biggerBatchesRaiseThroughputAndLatency() {
        var model = new BatchCostModel(5, 0.1);
        assertTrue(model.throughputPerSec(100) > 10 * model.throughputPerSec(1));
        assertTrue(model.avgItemLatencyMs(100, 1000) > model.avgItemLatencyMs(1, 1000));
        assertEquals(5.1, model.avgItemLatencyMs(1, 1000), 1e-9);
    }

    @Test
    void microBatcherFlushesOnSize() {
        List<List<Integer>> batches = new CopyOnWriteArrayList<>();
        try (var batcher = new MicroBatcher<Integer>(10, Duration.ofSeconds(10), batches::add)) {
            for (int i = 0; i < 25; i++) batcher.add(i);
            assertEquals(2, batches.size(), "two full batches flushed by size");
        }
        assertEquals(3, batches.size(), "close() flushed the remaining 5");
        assertEquals(5, batches.get(2).size());
    }

    @Test
    void microBatcherFlushesOnLinger() throws InterruptedException {
        List<List<Integer>> batches = new CopyOnWriteArrayList<>();
        try (var batcher = new MicroBatcher<Integer>(1_000, Duration.ofMillis(30), batches::add)) {
            batcher.add(1);
            batcher.add(2);
            long deadline = System.currentTimeMillis() + 2_000;
            while (batches.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(5);
            assertEquals(List.of(List.of(1, 2)), batches);
        }
    }

    @Test
    void parallelTakesSlowestNotSum() {
        List<Supplier<Integer>> calls = List.of(() -> sleep(100), () -> sleep(100), () -> sleep(100));
        try (var client = new FanOutClient()) {
            long t = System.nanoTime();
            assertEquals(List.of(100, 100, 100), client.parallel(calls));
            assertTrue((System.nanoTime() - t) / 1_000_000 < 250, "parallel should take ~100 ms, not 300");
        }
    }

    @Test
    void hedgingCutsTailWhenFirstAttemptIsSlow() {
        AtomicInteger attempts = new AtomicInteger();
        Supplier<Integer> call = () -> sleep(attempts.getAndIncrement() == 0 ? 2_000 : 20);
        try (var client = new FanOutClient()) {
            long t = System.nanoTime();
            assertEquals(20, client.hedged(call, Duration.ofMillis(50)));
            assertTrue((System.nanoTime() - t) / 1_000_000 < 1_000);
            assertEquals(2, attempts.get());
        }
    }

    @Test
    void noHedgeWhenFirstAttemptIsFast() throws InterruptedException {
        AtomicInteger attempts = new AtomicInteger();
        try (var client = new FanOutClient()) {
            // generous hedge delay: a cold JVM can take tens of ms to run the first task
            client.hedged(() -> { attempts.incrementAndGet(); return 1; }, Duration.ofMillis(500));
            Thread.sleep(700);
        }
        assertEquals(1, attempts.get());
    }

    private static int sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return ms;
    }
}
