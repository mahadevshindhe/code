package com.examples.concurrency.lab01;

import java.util.concurrent.CountDownLatch;

/** Lab 01: puts a thread into each observable state so the test can assert it. */
public final class ThreadStates {

    private ThreadStates() {
    }

    /** Returns a started thread that is WAITING on the latch until {@code release} counts down. */
    public static Thread waitingOn(CountDownLatch release) {
        return Thread.ofPlatform().name("waiter").start(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /** Returns a started thread that will be BLOCKED while the caller holds {@code monitor}. */
    public static Thread blockedOn(Object monitor) {
        return Thread.ofPlatform().name("blocked").start(() -> {
            synchronized (monitor) {
                // entered only after the owner releases the monitor
            }
        });
    }

    /** Spins until {@code t} reaches {@code expected}, or fails after timeoutMillis. */
    public static void awaitState(Thread t, Thread.State expected, long timeoutMillis) throws InterruptedException {
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000;
        while (t.getState() != expected) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError(t.getName() + " is " + t.getState() + ", expected " + expected);
            }
            Thread.sleep(1);
        }
    }
}
