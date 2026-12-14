package com.examples.concurrency.lab05;

import java.util.concurrent.Callable;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Lab 05: a bulkhead. At most {@code permits} callers run the protected call at once; callers
 * that cannot get a permit within the timeout are rejected instead of queueing forever.
 */
public final class ConcurrencyLimiter {

    private final Semaphore permits;
    private final long timeoutMillis;

    public ConcurrencyLimiter(int permits, long timeoutMillis) {
        this.permits = new Semaphore(permits, true);
        this.timeoutMillis = timeoutMillis;
    }

    public <T> T call(Callable<T> work) throws Exception {
        if (!permits.tryAcquire(timeoutMillis, TimeUnit.MILLISECONDS)) {
            throw new RejectedException("bulkhead full");
        }
        try {
            return work.call();
        } finally {
            permits.release();       // only release what we acquired
        }
    }

    public int available() {
        return permits.availablePermits();
    }

    public static final class RejectedException extends RuntimeException {
        public RejectedException(String message) {
            super(message);
        }
    }
}
