package com.examples.concurrency.lab09;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/**
 * Lab 09 (capstone): a lock-free token-bucket rate limiter. State is one immutable record behind
 * an AtomicReference, so refill-and-take is a single CAS. The clock is injected for testability.
 * This limits one JVM; a fleet-wide limit needs shared state (e.g. Redis) instead.
 */
public final class TokenBucket {

    private record State(double tokens, long lastRefillNanos) {
    }

    private final double capacity;
    private final double tokensPerNano;
    private final LongSupplier clock;
    private final AtomicReference<State> state;

    public TokenBucket(long capacity, long tokensPerSecond, LongSupplier nanoClock) {
        this.capacity = capacity;
        this.tokensPerNano = tokensPerSecond / 1e9;
        this.clock = nanoClock;
        this.state = new AtomicReference<>(new State(capacity, nanoClock.getAsLong()));
    }

    public boolean tryAcquire() {
        while (true) {
            State s = state.get();
            long now = clock.getAsLong();
            double refilled = Math.min(capacity, s.tokens() + (now - s.lastRefillNanos()) * tokensPerNano);
            if (refilled < 1) {
                return false;
            }
            if (state.compareAndSet(s, new State(refilled - 1, now))) {
                return true;
            }
        }
    }
}
