package com.examples.concurrency.lab06;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lab 06: a production-shaped thread pool. Contrast with Executors.newFixedThreadPool, whose
 * LinkedBlockingQueue is unbounded: under overload it hides the problem until the heap fills.
 */
public final class BoundedExecutors {

    private BoundedExecutors() {
    }

    /**
     * @param name      thread-name prefix (shows up in thread dumps and logs)
     * @param core      threads kept alive
     * @param max       threads allowed once the queue is full
     * @param queueSize waiting room; when full and at max threads, {@code onOverload} runs
     */
    public static ThreadPoolExecutor newBoundedPool(String name, int core, int max, int queueSize,
                                                    RejectedExecutionHandler onOverload) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                core, max,
                30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueSize),
                namedThreads(name),
                onOverload);
        pool.allowCoreThreadTimeOut(false);
        return pool;
    }

    public static ThreadFactory namedThreads(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return r -> Thread.ofPlatform()
                .name(prefix + "-" + seq.incrementAndGet())
                .daemon(false)
                .uncaughtExceptionHandler((t, e) ->
                        System.err.println("uncaught in " + t.getName() + ": " + e))
                .unstarted(r);
    }

    /** The two-phase shutdown from the ExecutorService javadoc. Returns true if it terminated cleanly. */
    public static boolean shutdownGracefully(ExecutorService pool, long timeout, TimeUnit unit) {
        pool.shutdown();                                  // stop accepting, finish queued work
        try {
            if (pool.awaitTermination(timeout, unit)) {
                return true;
            }
            pool.shutdownNow();                           // interrupt running, drop queued
            return pool.awaitTermination(timeout, unit);
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
