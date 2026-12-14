package com.examples.concurrency.lab04;

import java.util.concurrent.atomic.AtomicStampedReference;

/** Lab 04: defeating ABA. The stamp changes on every write, so A->B->A is still detected. */
public final class VersionedBox<T> {

    private final AtomicStampedReference<T> ref;

    public VersionedBox(T initial) {
        this.ref = new AtomicStampedReference<>(initial, 0);
    }

    /** Returns {value, stamp} as observed together. */
    public Snapshot<T> read() {
        int[] stamp = new int[1];
        T value = ref.get(stamp);
        return new Snapshot<>(value, stamp[0]);
    }

    public boolean compareAndSet(Snapshot<T> expected, T newValue) {
        return ref.compareAndSet(expected.value(), newValue, expected.stamp(), expected.stamp() + 1);
    }

    public record Snapshot<T>(T value, int stamp) {
    }
}
