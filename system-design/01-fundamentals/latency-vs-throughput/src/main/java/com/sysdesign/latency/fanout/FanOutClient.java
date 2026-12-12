package com.sysdesign.latency.fanout;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Calling several independent backends (price, stock, reviews) for one page.
 * <ul>
 *   <li>Sequential: latency = sum of the calls.</li>
 *   <li>Parallel: latency = the slowest call. Same work, much lower latency.</li>
 *   <li>Hedged: if the first attempt hasn't answered by the hedge delay (about p95),
 *       send a second attempt and take whichever answers first. Cuts the tail
 *       for a few percent extra load. Only for idempotent reads.</li>
 * </ul>
 * Uses virtual threads, so blocking calls are cheap.
 */
public class FanOutClient implements AutoCloseable {

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public <T> List<T> sequential(List<Supplier<T>> calls) {
        return calls.stream().map(Supplier::get).toList();
    }

    public <T> List<T> parallel(List<Supplier<T>> calls) {
        List<CompletableFuture<T>> futures = calls.stream()
                .map(c -> CompletableFuture.supplyAsync(c, executor))
                .toList();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    public <T> T hedged(Supplier<T> call, Duration hedgeAfter) {
        CompletableFuture<T> first = CompletableFuture.supplyAsync(call, executor);
        CompletableFuture<T> backup = new CompletableFuture<>();
        CompletableFuture.delayedExecutor(hedgeAfter.toNanos(), java.util.concurrent.TimeUnit.NANOSECONDS, executor)
                .execute(() -> {
                    if (!first.isDone()) {
                        CompletableFuture.supplyAsync(call, executor).whenComplete((v, e) -> {
                            if (e == null) backup.complete(v); else backup.completeExceptionally(e);
                        });
                    }
                });
        @SuppressWarnings("unchecked")
        T winner = (T) CompletableFuture.anyOf(first, backup).join();
        return winner;
    }

    @Override
    public void close() {
        executor.close();
    }
}
