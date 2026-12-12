package com.sysdesign.availability.degradation;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Calls a non-critical dependency with a timeout, and on failure or timeout returns a fallback
 * instead of failing the whole page. The page stays up with reduced function.
 * <p>
 * Example: the recommendations service is down, so the product page shows best-sellers from a cache.
 * Spring equivalent: Resilience4j {@code TimeLimiter} + {@code CircuitBreaker} with a fallback method (Module 09).
 */
public class GracefulDegradation implements AutoCloseable {

    public record Result<T>(T value, boolean degraded, String reason) {}

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public <T> Result<T> call(Supplier<T> primary, Duration timeout, Supplier<T> fallback) {
        try {
            T value = CompletableFuture.supplyAsync(primary, executor)
                    .orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                    .join();
            return new Result<>(value, false, "ok");
        } catch (RuntimeException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            String reason = cause instanceof java.util.concurrent.TimeoutException
                    ? "timeout after " + timeout.toMillis() + " ms"
                    : cause.getClass().getSimpleName() + ": " + cause.getMessage();
            return new Result<>(fallback.get(), true, reason);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow(); // abandon calls that timed out instead of waiting for them
    }
}
