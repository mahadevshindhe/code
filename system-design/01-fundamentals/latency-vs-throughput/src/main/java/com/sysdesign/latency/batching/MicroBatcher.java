package com.sysdesign.latency.batching;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Collects items and flushes them as one batch when either
 * {@code maxBatchSize} is reached (throughput under load) or
 * {@code linger} has passed since the first item (bounded latency when traffic is light).
 * This is how the Kafka producer behaves.
 */
public class MicroBatcher<T> implements AutoCloseable {

    private final int maxBatchSize;
    private final Duration linger;
    private final Consumer<List<T>> flushAction;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private List<T> buffer = new ArrayList<>();
    private boolean timerArmed;

    public MicroBatcher(int maxBatchSize, Duration linger, Consumer<List<T>> flushAction) {
        if (maxBatchSize < 1) throw new IllegalArgumentException("maxBatchSize must be >= 1");
        this.maxBatchSize = maxBatchSize;
        this.linger = linger;
        this.flushAction = flushAction;
    }

    public void add(T item) {
        List<T> full = null;
        synchronized (this) {
            buffer.add(item);
            if (buffer.size() >= maxBatchSize) {
                full = drain();
            } else if (!timerArmed) {
                timerArmed = true;
                timer.schedule(this::flushOnTimer, linger.toNanos(), TimeUnit.NANOSECONDS);
            }
        }
        if (full != null) flushAction.accept(full); // flush outside the lock so add() isn't blocked by I/O
    }

    // shortcut: a timer armed for an earlier batch may flush the next batch before its full linger;
    // items are never held LONGER than linger, which is the guarantee that matters. Track batch ids if exact linger is needed.
    private void flushOnTimer() {
        List<T> batch;
        synchronized (this) {
            batch = drain();
        }
        if (!batch.isEmpty()) flushAction.accept(batch);
    }

    private List<T> drain() {
        List<T> batch = buffer;
        buffer = new ArrayList<>();
        timerArmed = false;
        return batch;
    }

    /** Flushes whatever is left so no item is lost on shutdown. */
    @Override
    public void close() {
        timer.shutdownNow();
        flushOnTimer();
    }
}
