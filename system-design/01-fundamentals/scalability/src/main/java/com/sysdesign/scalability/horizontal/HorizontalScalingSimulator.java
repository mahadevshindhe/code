package com.sysdesign.scalability.horizontal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Measures throughput when the same load is served by 1..N identical instances.
 * <p>
 * Each instance has a fixed worker pool (its capacity, like Tomcat's max threads),
 * and each request takes {@code serviceTime} (like a downstream call).
 * Adding instances adds capacity, so throughput grows roughly linearly
 * until a shared resource ({@code sharedDbConnections}) becomes the bottleneck.
 */
public class HorizontalScalingSimulator {

    public record Result(int instances, int requests, long elapsedMillis, double throughputPerSec) {}

    private final int threadsPerInstance;
    private final Duration serviceTime;
    private final int sharedDbConnections;

    /**
     * @param sharedDbConnections capacity of the shared database; {@code Integer.MAX_VALUE} = unlimited
     */
    public HorizontalScalingSimulator(int threadsPerInstance, Duration serviceTime, int sharedDbConnections) {
        this.threadsPerInstance = threadsPerInstance;
        this.serviceTime = serviceTime;
        this.sharedDbConnections = sharedDbConnections;
    }

    public Result run(int instances, int requests) throws Exception {
        List<ExecutorService> pools = new ArrayList<>();
        for (int i = 0; i < instances; i++) pools.add(Executors.newFixedThreadPool(threadsPerInstance));
        var db = new Semaphore(sharedDbConnections);
        var rr = new AtomicInteger();

        long start = System.nanoTime();
        List<Future<?>> futures = new ArrayList<>(requests);
        for (int r = 0; r < requests; r++) {
            ExecutorService instance = pools.get(rr.getAndIncrement() % instances);
            futures.add(instance.submit(() -> handle(db)));
        }
        for (Future<?> f : futures) f.get();
        long elapsed = Duration.ofNanos(System.nanoTime() - start).toMillis();

        pools.forEach(ExecutorService::shutdown);
        return new Result(instances, requests, elapsed, requests * 1000.0 / Math.max(1, elapsed));
    }

    private Void handle(Semaphore db) throws InterruptedException {
        db.acquire();
        try {
            Thread.sleep(serviceTime);
        } finally {
            db.release();
        }
        return null;
    }
}
