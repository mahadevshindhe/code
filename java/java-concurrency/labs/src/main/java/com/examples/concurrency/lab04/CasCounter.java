package com.examples.concurrency.lab04;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

/**
 * Lab 04: a counter built on a raw compare-and-set loop through a VarHandle. This is the
 * pattern inside AtomicLong.incrementAndGet; writing it once makes "CAS retry" concrete.
 */
public final class CasCounter {

    private static final VarHandle VALUE;

    static {
        try {
            VALUE = MethodHandles.lookup().findVarHandle(CasCounter.class, "value", long.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private volatile long value;
    private volatile long retries;  // contention signal; approximate on purpose (lost updates allowed)

    public long incrementAndGet() {
        while (true) {
            long current = value;
            long next = current + 1;
            if (VALUE.compareAndSet(this, current, next)) {
                return next;
            }
            retries++;              // another thread won the race; loop and re-read
            Thread.onSpinWait();
        }
    }

    public long get() {
        return value;
    }

    public long retries() {
        return retries;
    }
}
