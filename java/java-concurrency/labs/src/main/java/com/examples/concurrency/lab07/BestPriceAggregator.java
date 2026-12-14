package com.examples.concurrency.lab07;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * Lab 07: scatter-gather with CompletableFuture.
 *
 * <ul>
 *   <li>Every call runs on the injected executor, never the common pool (blocking I/O would starve it).</li>
 *   <li>Each call gets its own timeout; a slow or failing vendor yields "no quote" rather than failing the whole request.</li>
 *   <li>allOf waits for all; the overall latency is bounded by the per-call timeout.</li>
 * </ul>
 * A timeout ends the waiting, not the remote call: the vendor thread may still be running.
 */
public final class BestPriceAggregator {

    private final Map<String, QuoteService> vendors;
    private final Executor executor;
    private final Duration perCallTimeout;

    public BestPriceAggregator(Map<String, QuoteService> vendors, Executor executor, Duration perCallTimeout) {
        this.vendors = Map.copyOf(vendors);
        this.executor = executor;
        this.perCallTimeout = perCallTimeout;
    }

    public record Best(String vendor, BigDecimal price, int quotesReceived) {
    }

    private record Quote(String vendor, BigDecimal price) {
    }

    public CompletableFuture<Optional<Best>> bestPrice(String sku) {
        List<CompletableFuture<Optional<Quote>>> calls = vendors.entrySet().stream()
                .map(e -> CompletableFuture
                        .supplyAsync(() -> callVendor(e.getValue(), sku), executor)
                        .orTimeout(perCallTimeout.toMillis(), TimeUnit.MILLISECONDS)
                        .thenApply(price -> Optional.of(new Quote(e.getKey(), price)))
                        .exceptionally(ex -> Optional.empty()))     // degrade, don't fail
                .toList();

        return CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new))
                .thenApply(ignored -> {
                    List<Quote> quotes = calls.stream()
                            .map(CompletableFuture::join)           // all done: join never blocks here
                            .flatMap(Optional::stream)
                            .toList();
                    return quotes.stream()
                            .min((a, b) -> a.price().compareTo(b.price()))
                            .map(q -> new Best(q.vendor(), q.price(), quotes.size()));
                });
    }

    private static BigDecimal callVendor(QuoteService service, String sku) {
        try {
            return service.quote(sku);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompletionException(e);
        } catch (Exception e) {
            throw new CompletionException(e);       // checked -> unchecked for the supplier
        }
    }
}
