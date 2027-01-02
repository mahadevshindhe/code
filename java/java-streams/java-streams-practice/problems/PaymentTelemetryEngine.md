# Architect Problem Statement: Real-Time Payment Telemetry & Fraud Pipeline

## Overview

You are designing the in-memory stream-processing engine for **PayPulse**, a high-throughput payment gateway. Incoming settlement events arrive as a bounded, closable stream of records. Your pipeline must compute risk telemetry, anomaly windows, and executive summaries in a single, idiomatic **Java 26** pass without materializing intermediate collections where avoidable.

---

## Domain Model

* `SettlementEvent(String eventId, String merchantId, String currency, BigDecimal amount, Instant timestamp, RiskTier tier, List<String> flags)`
* `RiskTier` enum: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`
* `EnrichedEvent(SettlementEvent event, double amountUsd, String sanctionsStatus)`
* `AnomalyWindow(String merchantId, Instant windowStart, Instant windowEnd, double deltaUsd, List<String> eventIds)`
* `MerchantSummary(String merchantId, long eventCount, double totalUsd, double maxUsd, double avgUsd, List<String> distinctFlags, boolean hasCritical)`
* `TelemetryReport(List<AnomalyWindow> anomalies, Map<String, MerchantSummary> byMerchant, double highestSingleUsd, Optional<SettlementEvent> firstCriticalEvent, long totalProcessed)`

---

## Architectural Requirements (Java 26 Streams)

### 1. Lifecycle & Source Hygiene
* Build a closable stream pipeline (`AutoCloseable` / `onClose`) that attaches audit/metrics hooks and guarantees upstream resource release.
* Guard against post-close reuse and handle empty or `null`-containing streams safely.

### 2. Filtering, Flattening & `mapMulti`
* Discard `null`, malformed, or zero/negative-amount events.
* Bound processing with `dropWhile` and `takeWhile` on ordered timestamps (`[windowStartInclusive, windowEndExclusive)`).
* Deduplicate events by `eventId` using stateful/keyed filtering.
* Expand and normalize `flags` (trim, uppercase, strip blanks) using `mapMulti` to avoid temporary `Stream` allocations from `flatMap`.

### 3. Stateful Windowing & Gatherers (JDK 26)
* **`Gatherers.windowSliding(2)`**: Detect consecutive velocity spikes for the same merchant where `|amount_2 - amount_1| >= spikeThresholdUsd` within 60 seconds.
* **`Gatherers.windowFixed(batchSize)`**: Emit fixed-size ledger-commit batches.
* **`Gatherers.scan`**: Compute running cumulative USD volume per event.
* **`Gatherers.mapConcurrent(maxConcurrency, ...)`**: Enrich events with FX conversion (defaulting unknown currencies to `1.0`) and external sanctions lookups while preserving encounter order.
* **Custom `Gatherer` (composed via `andThen`)**: Implement `suppressAfterCritical(int cooldownCount)` to drop up to `cooldownCount` consecutive `LOW`-tier heartbeat bursts immediately following a `CRITICAL` event. Reset the cooldown if another `CRITICAL` event arrives mid-cooldown.

### 4. Reductions & Collectors
* Compute `highestSingleUsd` via `reduce` / primitive `DoubleStream`, and compare candidate outliers using `Comparator.max` / `Comparator.min`.
* Aggregate per-merchant metrics using `Collectors.groupingBy` + `Collectors.teeing` (pairing summary statistics with distinct sorted risk flags and per-merchant `hasCritical` status).
* Locate `firstCriticalEvent` using short-circuiting (`filter` + `findFirst`).

### 5. Parallelism & Architect Guardrails
* Clearly separate sequential, order-dependent stages (sliding windows, `scan`, cooldown suppression, `findFirst`) from parallel-safe reductions.
* Document why `parallelStream()` is unsafe for stateful/ordered fraud checks and why bounded `Gatherers.mapConcurrent` is preferred for I/O-bound enrichment.

---

## Acceptance Criteria

* [ ] Upstream stream `onClose` hook executes on both empty and non-empty inputs.
* [ ] Events outside `[windowStartInclusive, windowEndExclusive)`, duplicates by `eventId`, `null` elements, and non-positive amounts are excluded.
* [ ] Flags are trimmed, uppercased, deduplicated, and stripped of blanks.
* [ ] `suppressAfterCritical(2)` drops at most 2 `LOW`-tier events after a `CRITICAL` event and resets on a new `CRITICAL` event.
* [ ] Velocity spike anomalies trigger when `gap <= 60s` and `deltaUsd >= spikeThresholdUsd`, and are ignored outside 60 seconds.
* [ ] `MerchantSummary.hasCritical()` is strictly isolated per merchant.