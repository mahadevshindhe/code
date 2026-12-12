package com.sysdesign.availability;

import com.sysdesign.availability.degradation.GracefulDegradation;
import com.sysdesign.availability.failover.FailoverClient;
import com.sysdesign.availability.failover.FailoverClient.AllEndpointsFailedException;
import com.sysdesign.availability.math.AvailabilityMath;
import com.sysdesign.availability.retry.RetryPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AvailabilityTest {

    @Test
    void downtimeBudgets() {
        assertEquals(Duration.ofMinutes(43).plusSeconds(12), AvailabilityMath.allowedDowntimePerMonth(0.999));
        assertEquals(52.56, AvailabilityMath.allowedDowntimePerYear(0.9999).toMillis() / 60_000.0, 0.01);
        assertEquals(3.0, AvailabilityMath.nines(0.999), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> AvailabilityMath.nines(1.5));
    }

    @Test
    void seriesLowersAndRedundancyRaisesAvailability() {
        assertEquals(0.995, AvailabilityMath.serial(0.999, 0.999, 0.999, 0.999, 0.999), 1e-3);
        assertEquals(0.9999, AvailabilityMath.redundant(0.99, 2), 1e-12);
        assertEquals(0.99, AvailabilityMath.redundant(0.99, 1), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> AvailabilityMath.redundant(0.99, 0));
    }

    @Test
    void mttrDrivesAvailability() {
        double slow = AvailabilityMath.fromMtbfMttr(Duration.ofDays(30), Duration.ofHours(4));
        double fast = AvailabilityMath.fromMtbfMttr(Duration.ofDays(30), Duration.ofMinutes(2));
        assertTrue(fast > slow);
        assertEquals(720.0 / 724.0, slow, 1e-9);
    }

    @Test
    void failoverSkipsFailingEndpointAndEjectsIt() {
        var clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        Set<String> down = new HashSet<>(Set.of("b"));
        List<String> attempted = new ArrayList<>();
        var client = new FailoverClient<>(List.of("a", "b", "c"), 2, Duration.ofSeconds(30), clock);

        for (int i = 0; i < 6; i++) {
            String served = client.call(ep -> {
                attempted.add(ep);
                if (down.contains(ep)) throw new IllegalStateException(ep + " down");
                return ep;
            });
            assertNotEquals("b", served);
        }
        assertEquals(List.of("a", "c"), client.healthyEndpoints(), "b ejected after 2 consecutive failures");
        assertEquals(2, attempted.stream().filter("b"::equals).count(), "no traffic to b once ejected");

        down.clear();
        clock.advance(Duration.ofSeconds(31));
        assertEquals(List.of("a", "b", "c"), client.healthyEndpoints(), "b gets traffic again after ejection time");
    }

    @Test
    void failoverThrowsWhenEverythingIsDown() {
        var client = new FailoverClient<>(List.of("a", "b"), 1, Duration.ofSeconds(30), Clock.systemUTC());
        var e = assertThrows(AllEndpointsFailedException.class,
                () -> client.call(ep -> { throw new IllegalStateException(ep + " down"); }));
        assertNotNull(e.getCause());
    }

    @Test
    void retrySucceedsAfterTransientFailuresWithGrowingJitteredDelays() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        var policy = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofMillis(300),
                e -> e instanceof IllegalStateException, new Random(1), d -> { });
        assertEquals("ok", policy.execute(() -> {
            if (calls.incrementAndGet() < 4) throw new IllegalStateException("503");
            return "ok";
        }));
        assertEquals(4, calls.get());
        List<Duration> delays = policy.delaysUsed();
        assertEquals(3, delays.size());
        long[] caps = {100, 200, 300}; // 100, 200, then capped at maxDelay 300
        for (int i = 0; i < 3; i++) assertTrue(delays.get(i).toMillis() <= caps[i], "delay " + i + " = " + delays.get(i));
    }

    @Test
    void retryGivesUpOnNonRetryableAndAfterMaxAttempts() {
        AtomicInteger calls = new AtomicInteger();
        var policy = new RetryPolicy(3, Duration.ofMillis(10), Duration.ofMillis(10),
                e -> e instanceof IllegalStateException, new Random(1), d -> { });

        assertThrows(IllegalArgumentException.class, () -> policy.execute(() -> {
            calls.incrementAndGet();
            throw new IllegalArgumentException("400 Bad Request");
        }));
        assertEquals(1, calls.get(), "4xx is not retried");

        calls.set(0);
        assertThrows(IllegalStateException.class, () -> policy.execute(() -> {
            calls.incrementAndGet();
            throw new IllegalStateException("503");
        }));
        assertEquals(3, calls.get());
    }

    @Test
    void degradationFallsBackOnTimeoutAndError() {
        try (var g = new GracefulDegradation()) {
            var ok = g.call(() -> "fresh", Duration.ofMillis(500), () -> "fallback");
            assertEquals("fresh", ok.value());
            assertFalse(ok.degraded());

            var slow = g.call(() -> { sleep(2_000); return "late"; }, Duration.ofMillis(50), () -> "fallback");
            assertEquals("fallback", slow.value());
            assertTrue(slow.reason().startsWith("timeout"));

            var broken = g.call(() -> { throw new IllegalStateException("down"); }, Duration.ofMillis(500), () -> "fallback");
            assertTrue(broken.degraded());
            assertTrue(broken.reason().contains("down"));
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static final class MutableClock extends Clock {
        private Instant now;
        MutableClock(Instant start) { this.now = start; }
        void advance(Duration d) { now = now.plus(d); }
        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }
}
