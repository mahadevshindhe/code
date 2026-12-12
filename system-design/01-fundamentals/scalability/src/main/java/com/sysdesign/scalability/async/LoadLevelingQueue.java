package com.sysdesign.scalability.async;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Queue-based load leveling: the API accepts work quickly (HTTP 202 Accepted)
 * and a fixed pool of workers drains the queue at the rate the backend can handle.
 * <p>
 * The queue is bounded on purpose. When it is full, {@link #submit} rejects the task
 * (backpressure, HTTP 429/503) instead of letting memory grow until the JVM dies.
 * In production the queue is Kafka, RabbitMQ or SQS, and workers scale on queue depth.
 */
public class LoadLevelingQueue<T> implements AutoCloseable {

    private final BlockingQueue<T> queue;
    private final ExecutorService workers;
    private final AtomicInteger processed = new AtomicInteger();
    private final AtomicInteger rejected = new AtomicInteger();
    private volatile boolean running = true;

    public LoadLevelingQueue(int capacity, int workerCount, Consumer<T> handler) {
        this.queue = new ArrayBlockingQueue<>(capacity);
        this.workers = Executors.newFixedThreadPool(workerCount);
        for (int i = 0; i < workerCount; i++) {
            workers.submit(() -> {
                while (running || !queue.isEmpty()) {
                    T task = queue.poll(50, TimeUnit.MILLISECONDS);
                    if (task == null) continue;
                    try {
                        handler.accept(task);
                    } finally {
                        processed.incrementAndGet();
                    }
                }
                return null;
            });
        }
    }

    /** @return false when the queue is full: tell the caller to retry later */
    public boolean submit(T task) {
        boolean accepted = queue.offer(task);
        if (!accepted) rejected.incrementAndGet();
        return accepted;
    }

    public int processed() { return processed.get(); }
    public int rejected() { return rejected.get(); }
    public int depth() { return queue.size(); }

    /** Stops taking work and waits for the queue to drain. */
    @Override
    public void close() throws InterruptedException {
        running = false;
        workers.shutdown();
        if (!workers.awaitTermination(30, TimeUnit.SECONDS)) workers.shutdownNow();
    }
}
