package com.example.problems;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static com.example.problems.PaymentTelemetryEngine.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PaymentTelemetryEngineTest {

    private final PaymentTelemetryEngine engine = new PaymentTelemetryEngine();
    private final Instant baseTime = Instant.parse("2027-01-02T10:00:00Z");
    private final Map<String, Double> fxToUsd = Map.of(
            "USD", 1.0,
            "EUR", 1.10,
            "INR", 0.012
    );

    private SettlementEvent event(
            String id,
            String merchant,
            String currency,
            double amount,
            long offsetSeconds,
            RiskTier tier,
            List<String> flags
    ) {
        return new SettlementEvent(
                id,
                merchant,
                currency,
                BigDecimal.valueOf(amount),
                baseTime.plusSeconds(offsetSeconds),
                tier,
                flags
        );
    }

    @Test
    @DisplayName("Should close upstream stream, deduplicate by eventId, and filter invalid/out-of-window events")
    void shouldCleanBoundAndCloseStream() {
        var streamClosed = new AtomicBoolean(false);

        var e1 = new SettlementEvent("evt-1", "M1", "USD", BigDecimal.valueOf(100), baseTime.plusSeconds(10), RiskTier.LOW, List.of(" ok "));
        var e1Dup = new SettlementEvent("evt-1", "M1", "USD", BigDecimal.valueOf(999), baseTime.plusSeconds(15), RiskTier.LOW, List.of("dup"));
        var zeroAmount = new SettlementEvent("evt-2", "M1", "USD", BigDecimal.ZERO, baseTime.plusSeconds(20), RiskTier.LOW, List.of());
        var beforeWindow = new SettlementEvent("evt-0", "M1", "USD", BigDecimal.valueOf(50), baseTime.minusSeconds(5), RiskTier.LOW, List.of());
        var afterWindow = new SettlementEvent("evt-3", "M1", "USD", BigDecimal.valueOf(50), baseTime.plusSeconds(120), RiskTier.LOW, List.of());

        Stream<SettlementEvent> rawStream = Stream.of(beforeWindow, e1, e1Dup, zeroAmount, afterWindow)
                .onClose(() -> streamClosed.set(true));

        TelemetryReport report = engine.process(
                rawStream,
                baseTime,
                baseTime.plusSeconds(60),
                500.0,
                fxToUsd,
                e -> "CLEAR"
        );

        assertThat(streamClosed).isTrue();
        assertThat(report.totalProcessed()).isEqualTo(1L);
        assertThat(report.highestSingleUsd()).isEqualTo(100.0);
        assertThat(report.byMerchant()).containsKey("M1");
        assertThat(report.byMerchant().get("M1").distinctFlags()).containsExactly("OK");
    }

    @Test
    @DisplayName("Should detect velocity spike anomaly within 60 seconds using sliding window")
    void shouldDetectVelocitySpikeAnomaly() {
        var e1 = new SettlementEvent("evt-10", "M2", "USD", BigDecimal.valueOf(100), baseTime.plusSeconds(5), RiskTier.LOW, List.of());
        var e2 = new SettlementEvent("evt-11", "M2", "USD", BigDecimal.valueOf(750), baseTime.plusSeconds(35), RiskTier.HIGH, List.of("velocity"));

        TelemetryReport report = engine.process(
                Stream.of(e1, e2),
                baseTime,
                baseTime.plusSeconds(60),
                500.0,
                fxToUsd,
                e -> "CLEAR"
        );

        assertThat(report.anomalies()).hasSize(1);
        var anomaly = report.anomalies().getFirst();
        assertThat(anomaly.merchantId()).isEqualTo("M2");
        assertThat(anomaly.deltaUsd()).isEqualTo(650.0);
        assertThat(anomaly.eventIds()).containsExactly("evt-10", "evt-11");
    }

    @Test
    @DisplayName("Should suppress two LOW-tier events immediately following a CRITICAL event")
    void shouldSuppressLowTierBurstAfterCritical() {
        var critical = new SettlementEvent("evt-c1", "M3", "USD", BigDecimal.valueOf(1000), baseTime.plusSeconds(1), RiskTier.CRITICAL, List.of("fraud"));
        var suppressed1 = new SettlementEvent("evt-l1", "M3", "USD", BigDecimal.valueOf(10), baseTime.plusSeconds(2), RiskTier.LOW, List.of());
        var suppressed2 = new SettlementEvent("evt-l2", "M3", "USD", BigDecimal.valueOf(10), baseTime.plusSeconds(3), RiskTier.LOW, List.of());
        var kept = new SettlementEvent("evt-l3", "M3", "USD", BigDecimal.valueOf(25), baseTime.plusSeconds(4), RiskTier.LOW, List.of());

        TelemetryReport report = engine.process(
                Stream.of(critical, suppressed1, suppressed2, kept),
                baseTime,
                baseTime.plusSeconds(60),
                5000.0,
                fxToUsd,
                e -> "REVIEW"
        );

        assertThat(report.firstCriticalEvent())
                .isPresent()
                .get()
                .extracting(SettlementEvent::eventId)
                .isEqualTo("evt-c1");

        // Only critical + evt-l3 should remain after cooldown suppression
        assertThat(report.byMerchant().get("M3").eventCount()).isEqualTo(2L);
        assertThat(report.byMerchant().get("M3").totalUsd()).isEqualTo(1025.0);
    }

    @Nested
    @DisplayName("Lifecycle, Bounds, and Deduplication")
    class LifecycleAndBoundsTests {

        @Test
        @DisplayName("Closes upstream stream on completion and handles empty stream safely")
        void closesEmptyStreamSafely() {
            var closed = new AtomicBoolean(false);
            Stream<SettlementEvent> empty = Stream.<SettlementEvent>empty()
                    .onClose(() -> closed.set(true));

            TelemetryReport report = engine.process(
                    empty,
                    baseTime,
                    baseTime.plusSeconds(60),
                    500.0,
                    fxToUsd,
                    e -> "CLEAR"
            );

            assertThat(closed).isTrue();
            assertThat(report.totalProcessed()).isZero();
            assertThat(report.highestSingleUsd()).isZero();
            assertThat(report.firstCriticalEvent()).isEmpty();
            assertThat(report.anomalies()).isEmpty();
            assertThat(report.byMerchant()).isEmpty();
        }

        @Test
        @DisplayName("Drops nulls, zero/negative amounts, duplicates, and out-of-window events")
        void filtersInvalidDuplicatesAndOutOfWindow() {
            var closed = new AtomicBoolean(false);
            var valid = event("e-1", "M1", "USD", 100.0, 10, RiskTier.LOW, List.of(" ok "));
            var duplicate = event("e-1", "M1", "USD", 999.0, 15, RiskTier.HIGH, List.of("dup"));
            var zero = event("e-2", "M1", "USD", 0.0, 20, RiskTier.LOW, List.of());
            var negative = event("e-3", "M1", "USD", -25.0, 25, RiskTier.LOW, List.of());
            var before = event("e-0", "M1", "USD", 50.0, -1, RiskTier.LOW, List.of());
            var after = event("e-4", "M1", "USD", 50.0, 60, RiskTier.LOW, List.of()); // end is exclusive

            Stream<SettlementEvent> input = Stream.of(null, before, valid, duplicate, zero, negative, after)
                    .onClose(() -> closed.set(true));

            TelemetryReport report = engine.process(
                    input,
                    baseTime,
                    baseTime.plusSeconds(60),
                    500.0,
                    fxToUsd,
                    e -> "CLEAR"
            );

            assertThat(closed).isTrue();
            assertThat(report.totalProcessed()).isEqualTo(1L);
            assertThat(report.highestSingleUsd()).isCloseTo(100.0, within(1e-9));
            assertThat(report.byMerchant().get("M1").distinctFlags()).containsExactly("OK");
        }

        @Test
        @DisplayName("Normalizes, trims, uppercases, and strips blank flags via mapMulti")
        void normalizesFlags() {
            var e = event(
                    "e-flag",
                    "M1",
                    "USD",
                    200.0,
                    5,
                    RiskTier.MEDIUM,
                    List.of(" velocity ", "", "   ", "geo_mismatch", "GEO_MISMATCH")
            );

            TelemetryReport report = engine.process(
                    Stream.of(e),
                    baseTime,
                    baseTime.plusSeconds(60),
                    500.0,
                    fxToUsd,
                    ev -> "CLEAR"
            );

            assertThat(report.byMerchant().get("M1").distinctFlags())
                    .containsExactlyInAnyOrder("GEO_MISMATCH", "VELOCITY");
        }
    }

    @Nested
    @DisplayName("Gatherers: Cooldown, Enrichment, and Windowing")
    class GathererTests {

        @Test
        @DisplayName("Suppresses up to two LOW events after CRITICAL and resets cooldown on new CRITICAL")
        void cooldownSuppressesAndResetsOnNewCritical() {
            var e1 = event("c1", "M1", "USD", 1000.0, 1, RiskTier.CRITICAL, List.of("fraud"));
            var l1 = event("l1", "M1", "USD", 10.0, 2, RiskTier.LOW, List.of());
            var c2 = event("c2", "M1", "USD", 2000.0, 3, RiskTier.CRITICAL, List.of("sanctions"));
            var l2 = event("l2", "M1", "USD", 10.0, 4, RiskTier.LOW, List.of());
            var l3 = event("l3", "M1", "USD", 10.0, 5, RiskTier.LOW, List.of());
            var l4 = event("l4", "M1", "USD", 75.0, 6, RiskTier.LOW, List.of());

            TelemetryReport report = engine.process(
                    Stream.of(e1, l1, c2, l2, l3, l4),
                    baseTime,
                    baseTime.plusSeconds(60),
                    10_000.0,
                    fxToUsd,
                    ev -> "REVIEW"
            );

            assertThat(report.firstCriticalEvent())
                    .isPresent()
                    .get()
                    .extracting(SettlementEvent::eventId)
                    .isEqualTo("c1");

            MerchantSummary summary = report.byMerchant().get("M1");
            assertThat(summary.eventCount()).isEqualTo(3L); // c1, c2, l4
            assertThat(summary.totalUsd()).isCloseTo(3075.0, within(1e-9));
        }

        @Test
        @DisplayName("Invokes sanctions lookup for each valid event and applies FX rates")
        void appliesFxAndSanctionsLookup() {
            var lookups = new AtomicInteger(0);
            var eurEvent = event("eur-1", "M1", "EUR", 100.0, 5, RiskTier.LOW, List.of());
            var unknownCcy = event("jpy-1", "M1", "JPY", 50.0, 10, RiskTier.LOW, List.of()); // fallback 1.0

            TelemetryReport report = engine.process(
                    Stream.of(eurEvent, unknownCcy),
                    baseTime,
                    baseTime.plusSeconds(60),
                    500.0,
                    fxToUsd,
                    ev -> {
                        lookups.incrementAndGet();
                        return "CLEAR";
                    }
            );

            assertThat(lookups.get()).isEqualTo(2);
            assertThat(report.byMerchant().get("M1").totalUsd()).isCloseTo(160.0, within(1e-9));
            assertThat(report.highestSingleUsd()).isCloseTo(110.0, within(1e-9));
        }

        @ParameterizedTest
        @ValueSource(doubles = {499.99, 500.0, 750.0})
        @DisplayName("Detects sliding-window spike anomalies at or above threshold within 60s")
        void slidingWindowSpikeThreshold(double secondAmount) {
            var a = event("s-1", "M2", "USD", 100.0, 1, RiskTier.LOW, List.of());
            var b = event("s-2", "M2", "USD", secondAmount, 59, RiskTier.HIGH, List.of());

            TelemetryReport report = engine.process(
                    Stream.of(a, b),
                    baseTime,
                    baseTime.plusSeconds(120),
                    500.0,
                    fxToUsd,
                    ev -> "CLEAR"
            );

            double delta = Math.abs(secondAmount - 100.0);
            if (delta >= 500.0) {
                assertThat(report.anomalies()).hasSize(1);
                assertThat(report.anomalies().getFirst().deltaUsd()).isCloseTo(delta, within(1e-9));
                assertThat(report.anomalies().getFirst().eventIds()).containsExactly("s-1", "s-2");
            } else {
                assertThat(report.anomalies()).isEmpty();
            }
        }

        @Test
        @DisplayName("Ignores large delta if consecutive events are more than 60s apart")
        void ignoresSpikeOutside60sWindow() {
            var a = event("t-1", "M2", "USD", 100.0, 1, RiskTier.LOW, List.of());
            var b = event("t-2", "M2", "USD", 5000.0, 62, RiskTier.HIGH, List.of());

            TelemetryReport report = engine.process(
                    Stream.of(a, b),
                    baseTime,
                    baseTime.plusSeconds(120),
                    500.0,
                    fxToUsd,
                    ev -> "CLEAR"
            );

            assertThat(report.anomalies()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Aggregations & Regression Checks")
    class AggregationTests {

        @Test
        @DisplayName("Isolates per-merchant stats and scopes hasCritical to the merchant")
        void computesPerMerchantSummaryWithScopedHasCritical() {
            var m1Low = event("m1-1", "M1", "USD", 50.0, 1, RiskTier.LOW, List.of("a"));
            var m2Crit = event("m2-1", "M2", "USD", 900.0, 2, RiskTier.CRITICAL, List.of("b"));

            TelemetryReport report = engine.process(
                    Stream.of(m1Low, m2Crit),
                    baseTime,
                    baseTime.plusSeconds(60),
                    5000.0,
                    fxToUsd,
                    ev -> "CLEAR"
            );

            MerchantSummary m1 = report.byMerchant().get("M1");
            MerchantSummary m2 = report.byMerchant().get("M2");

            assertThat(m1.eventCount()).isEqualTo(1L);
            assertThat(m1.avgUsd()).isCloseTo(50.0, within(1e-9));
            assertThat(m2.hasCritical()).isTrue();

            assertThat(m1.hasCritical()).isFalse();
        }
    }
}