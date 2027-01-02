package com.example.problems;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Gatherer;
import java.util.stream.Gatherers;
import java.util.stream.Stream;

public final class PaymentTelemetryEngine {

    public enum RiskTier {LOW, MEDIUM, HIGH, CRITICAL}

    public record SettlementEvent(String eventId, String merchantId, String currency, BigDecimal amount,
                                  Instant timestamp, RiskTier tier, List<String> flags) {
    }

    public record EnrichedEvent(SettlementEvent event, double amountUsd, String sanctionsStatus) {
    }

    public record AnomalyWindow(String merchantId, Instant windowStart, Instant windowEnd, double deltaUsd,
                                List<String> eventIds) {
    }

    public record MerchantSummary(String merchantId, long eventCount, double totalUsd, double maxUsd, double avgUsd,
                                  List<String> distinctFlags, boolean hasCritical) {
    }

    public record TelemetryReport(List<AnomalyWindow> anomalies, Map<String, MerchantSummary> byMerchant,
                                  double highestSingleUsd, Optional<SettlementEvent> firstCriticalEvent,
                                  long totalProcessed) {
    }

    // 1. Keyed deduplication predicate (for sequential/ordered pre-passes)
    public static <T> Predicate<T> distinctByKey(java.util.function.Function<? super T, ?> keyExtractor) {
        Set<Object> seen = ConcurrentHashMap.newKeySet();
        return item -> seen.add(keyExtractor.apply(item));
    }

    // 2. Custom Gatherer: suppress LOW-tier events for 2 events after a CRITICAL event
    public static Gatherer<EnrichedEvent, int[], EnrichedEvent> suppressAfterCritical(int cooldownCount) {
        return Gatherer.ofSequential(
                () -> new int[1], // remaining cooldown counter
                (state, element, downstream) -> {
                    if (element.event().tier() == RiskTier.CRITICAL) {
                        state[0] = cooldownCount;
                        return downstream.push(element);
                    }
                    if (state[0] > 0 && element.event().tier() == RiskTier.LOW) {
                        state[0]--;
                        return true; // drop noise, keep streaming
                    }
                    return downstream.push(element);
                }
        );
    }

    public TelemetryReport process(
            Stream<SettlementEvent> rawStream,
            Instant windowStartInclusive,
            Instant windowEndExclusive,
            double spikeThresholdUsd,
            Map<String, Double> fxToUsd,
            java.util.function.Function<SettlementEvent, String> sanctionsLookup
    ) {
        var processedCounter = new java.util.concurrent.atomic.LongAdder();

        // Lifecycle hooks + bounded window + deduplication + mapMulti flag audit
        List<EnrichedEvent> enrichedPipeline;
        try (Stream<SettlementEvent> bounded = rawStream
                .onClose(() -> System.out.println("Telemetry stream closed"))
                .filter(Objects::nonNull)
                .filter(e -> e.amount() != null && e.amount().signum() > 0)
                .dropWhile(e -> e.timestamp().isBefore(windowStartInclusive))
                .takeWhile(e -> e.timestamp().isBefore(windowEndExclusive))
                .filter(distinctByKey(SettlementEvent::eventId))) {

            // Gatherers: concurrent enrichment (bounded) -> custom stateful cooldown gatherer
            Gatherer<SettlementEvent, ?, EnrichedEvent> enrichmentAndCooldown =
                    Gatherers.<SettlementEvent, EnrichedEvent>mapConcurrent(
                                    8,
                                    e -> {
                                        double rate = fxToUsd.getOrDefault(e.currency(), 1.0);
                                        double usd = e.amount().doubleValue() * rate;
                                        String status = sanctionsLookup.apply(e);
                                        return new EnrichedEvent(e, usd, status);
                                    })
                            .andThen(suppressAfterCritical(2));

            // Note: mapConcurrent requires feeding a Stream<SettlementEvent> directly
            List<SettlementEvent> validEvents = bounded
                    .peek(e -> processedCounter.increment())
                    .toList();

            // Example of mapMulti for zero-allocation flag flattening (audit side-check)
            Map<String, List<String>> flagsByEvent = validEvents.stream()
                    .<Map.Entry<String, String>>mapMulti((e, consumer) -> {
                if (e.flags() != null) {
                    for (String f : e.flags()) {
                        if (f != null && !f.isBlank()) {
                            consumer.accept(Map.entry(e.eventId(), f.trim().toUpperCase(Locale.ROOT)));
                        }
                    }
                }
            })
                    .collect(Collectors.groupingBy(
                            Map.Entry::getKey,
                            Collectors.mapping(Map.Entry::getValue, Collectors.toUnmodifiableList())
                    ));

            enrichedPipeline = validEvents.stream()
                    .gather(Gatherers.mapConcurrent(8, e -> {
                        double rate = fxToUsd.getOrDefault(e.currency(), 1.0);
                        double usd = e.amount().doubleValue() * rate;
                        List<String> normFlags = flagsByEvent.getOrDefault(e.eventId(), List.of());
                        var normalized = new SettlementEvent(
                                e.eventId(), e.merchantId(), e.currency(),
                                e.amount(), e.timestamp(), e.tier(), normFlags
                        );
                        return new EnrichedEvent(normalized, usd, sanctionsLookup.apply(e));
                    }))
                    .gather(suppressAfterCritical(2))
                    .toList();

            // Gatherers.scan: running cumulative USD volume (demonstrates stateful projection)
            List<Double> cumulativeUsd = enrichedPipeline.stream()
                    .gather(Gatherers.scan(() -> 0.0, (acc, item) -> acc + item.amountUsd()))
                    .toList();
            if (!cumulativeUsd.isEmpty()) {
                // Available for observability/metrics export
                double ignoredRunningTotal = cumulativeUsd.getLast();
            }

            // Gatherers.windowFixed: ledger batching check
            List<List<EnrichedEvent>> commitBatches = enrichedPipeline.stream()
                    .gather(Gatherers.windowFixed(50))
                    .toList();
            int ignoredBatchCount = commitBatches.size();

            // Gatherers.windowSliding(2): consecutive velocity spike detection per merchant
            List<AnomalyWindow> anomalies = enrichedPipeline.stream()
                    .collect(Collectors.groupingBy(
                            ee -> ee.event().merchantId(),
                            Collectors.collectingAndThen(Collectors.toList(), list ->
                                    list.stream()
                                            .sorted(Comparator.comparing(ee -> ee.event().timestamp()))
                                            .gather(Gatherers.windowSliding(2))
                                            .filter(pair -> pair.size() == 2)
                                            .filter(pair -> {
                                                var a = pair.get(0);
                                                var b = pair.get(1);
                                                Duration gap = Duration.between(a.event().timestamp(), b.event().timestamp());
                                                double delta = Math.abs(b.amountUsd() - a.amountUsd());
                                                return !gap.isNegative() && gap.toSeconds() <= 60 && delta >= spikeThresholdUsd;
                                            })
                                            .map(pair -> new AnomalyWindow(
                                                    pair.get(0).event().merchantId(),
                                                    pair.get(0).event().timestamp(),
                                                    pair.get(1).event().timestamp(),
                                                    Math.abs(pair.get(1).amountUsd() - pair.get(0).amountUsd()),
                                                    List.of(pair.get(0).event().eventId(), pair.get(1).event().eventId())
                                            ))
                                            .toList()
                            )
                    ))
                    .values().stream()
                    .flatMap(List::stream)
                    .toList();

            Set<String> criticalMerchants = enrichedPipeline.stream()
                    .filter(ee -> ee.event().tier() == RiskTier.CRITICAL)
                    .map(ee -> ee.event().merchantId())
                    .collect(Collectors.toSet());

            // Collectors.groupingBy + Collectors.teeing: rich per-merchant summary
            Map<String, MerchantSummary> byMerchant = enrichedPipeline.stream()
                    .collect(Collectors.groupingBy(
                            ee -> ee.event().merchantId(),
                            Collectors.teeing(
                                    Collectors.summarizingDouble(EnrichedEvent::amountUsd),
                                    Collectors.collectingAndThen(
                                            Collectors.flatMapping(
                                                    ee -> ee.event().flags().stream(),
                                                    Collectors.toCollection(TreeSet::new)
                                            ),
                                            List::copyOf
                                    ),
                                    (stats, flags) -> new MerchantSummary(
                                            "", // populated below with key if needed
                                            stats.getCount(),
                                            stats.getSum(),
                                            stats.getMax(),
                                            stats.getAverage(),
                                            flags,
                                            false // populated below, needs the merchant key
                                    )
                            )
                    ))
                    .entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            Map.Entry::getKey,
                            entry -> {
                                var s = entry.getValue();
                                return new MerchantSummary(
                                        entry.getKey(), s.eventCount(), s.totalUsd(),
                                        s.maxUsd(), s.avgUsd(), s.distinctFlags(),
                                        criticalMerchants.contains(entry.getKey())
                                );
                            }
                    ));

            // Java 26 Comparator.max / min + primitive DoubleStream reduction
            double highestSingleUsd = enrichedPipeline.stream()
                    .mapToDouble(EnrichedEvent::amountUsd)
                    .reduce(0.0, Double::max);

            Optional<EnrichedEvent> maxEvent = enrichedPipeline.stream()
                    .reduce((a, b) -> Comparator.<EnrichedEvent>comparingDouble(EnrichedEvent::amountUsd)
                            .compare(a, b) >= 0 ? a : b);
            // Note: Comparator.max(a, b) is also available directly in JDK 26 for a given Comparator
            if (maxEvent.isPresent() && enrichedPipeline.size() > 1) {
                var cmp = Comparator.comparingDouble(EnrichedEvent::amountUsd);
                EnrichedEvent sampleMax = cmp.max(enrichedPipeline.getFirst(), enrichedPipeline.getLast()); //
                Objects.requireNonNull(sampleMax);
            }

            // Short-circuiting search
            Optional<SettlementEvent> firstCritical = enrichedPipeline.stream()
                    .map(EnrichedEvent::event)
                    .filter(e -> e.tier() == RiskTier.CRITICAL)
                    .findFirst();

            return new TelemetryReport(
                    anomalies,
                    byMerchant,
                    highestSingleUsd,
                    firstCritical,
                    processedCounter.sum()
            );
        }
    }
}
