package com.sysdesign.availability.retry;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.function.Predicate;

/**
 * Retries transient failures with exponential backoff and full jitter:
 * <pre>sleep = random(0, min(maxDelay, baseDelay × 2^attempt))</pre>
 * Backoff gives the failing service time to recover; jitter spreads retries out so
 * thousands of clients don't retry at the same instant (a retry storm).
 * <p>
 * Retry only idempotent operations and only transient errors (timeouts, 503, connection reset),
 * never 400/401/404. Spring equivalents: Resilience4j {@code Retry}, Spring {@code @Retryable}.
 */
public class RetryPolicy {

    /** Lets tests replace Thread.sleep. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration d) throws InterruptedException;
    }

    private final int maxAttempts;
    private final Duration baseDelay;
    private final Duration maxDelay;
    private final Predicate<Exception> retryable;
    private final Random random;
    private final Sleeper sleeper;
    private final List<Duration> delaysUsed = new ArrayList<>();

    public RetryPolicy(int maxAttempts, Duration baseDelay, Duration maxDelay,
                       Predicate<Exception> retryable, Random random, Sleeper sleeper) {
        if (maxAttempts < 1) throw new IllegalArgumentException("maxAttempts must be >= 1");
        this.maxAttempts = maxAttempts;
        this.baseDelay = baseDelay;
        this.maxDelay = maxDelay;
        this.retryable = retryable;
        this.random = random;
        this.sleeper = sleeper;
    }

    public <T> T execute(Callable<T> call) throws Exception {
        for (int attempt = 0; ; attempt++) {
            try {
                return call.call();
            } catch (Exception e) {
                if (attempt + 1 >= maxAttempts || !retryable.test(e)) throw e;
                Duration delay = delayFor(attempt);
                delaysUsed.add(delay);
                sleeper.sleep(delay);
            }
        }
    }

    Duration delayFor(int attempt) {
        long cap = Math.min(maxDelay.toMillis(), baseDelay.toMillis() * (1L << Math.min(attempt, 30)));
        return Duration.ofMillis(cap == 0 ? 0 : random.nextLong(cap + 1));
    }

    public List<Duration> delaysUsed() { return List.copyOf(delaysUsed); }
}
